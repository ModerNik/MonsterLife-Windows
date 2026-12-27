package monsterlife;

import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import javax.swing.*;
import javax.swing.text.AttributeSet;
import javax.swing.text.BadLocationException;
import javax.swing.text.PlainDocument;

/** Resizable Swing presentation surface for the real ANGLE framebuffer. */
public final class DesktopGameWindow implements AutoCloseable {
    private final GraphicsHost graphics;
    private final JFrame frame;
    private final GamePanel game;
    private final boolean direct;
    private final JLabel status=new JLabel("Starting original game…");
    private String latestStatus=status.getText();
    private final Timer restoreStatus=new Timer(8000,e->status.setText(latestStatus));
    private final AtomicReference<GameInput> input=new AtomicReference<>();
    private volatile boolean open=true;
    private boolean pointerDown;
    private int lastX,lastY,lastWidth,lastHeight;

    public DesktopGameWindow(GraphicsHost graphics){
        if(GraphicsEnvironment.isHeadless())throw new IllegalStateException("Interactive test requires a Windows desktop session");
        this.graphics=graphics;
        this.game=new GamePanel(graphics.width,graphics.height);
        String title="Monster Life — Windows Native Test";
        if (Boolean.getBoolean("monsterlife.lizardLab") && Boolean.getBoolean("monsterlife.isolatedRun")) {
            String slot=switch (System.getProperty("monsterlife.lizardSlot","")) {
                case "shop" -> "Shop";
                case "battle" -> "Battle";
                case "nursery" -> "Nursery";
                default -> "Lab";
            };
            title="Monster Life — Lizardster "+slot+" (separate test save)";
        }
        frame=new JFrame(title);
        onEdtAndWait(()->{
            frame.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
            frame.setLayout(new BorderLayout());
            frame.add(game,BorderLayout.CENTER);status.setBorder(BorderFactory.createEmptyBorder(4,8,4,8));frame.add(status,BorderLayout.SOUTH);
            frame.setMinimumSize(new Dimension(480,300));frame.setSize(1280,780);
            if(Boolean.getBoolean("monsterlife.offscreenWindow") && Integer.getInteger("monsterlife.windowTestFrames",0)>0){
                frame.setAutoRequestFocus(false);
                frame.setLocation(-16000,-16000);
            }else{
                frame.setLocationByPlatform(true);
                frame.setExtendedState(JFrame.MAXIMIZED_BOTH);
            }
            restoreStatus.setRepeats(false);
            frame.getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke("released SPACE"),"shake");
            frame.getRootPane().getActionMap().put("shake",new AbstractAction(){
                @Override public void actionPerformed(ActionEvent event){
                    GameInput target=input.get();
                    if(target!=null)target.requestShake();
                }
            });
            for(boolean down:new boolean[]{true,false}){
                String action=down?"backDown":"backUp";
                frame.getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
                    .put(KeyStroke.getKeyStroke(down?"pressed ESCAPE":"released ESCAPE"),action);
                frame.getRootPane().getActionMap().put(action,new AbstractAction(){
                    @Override public void actionPerformed(ActionEvent event){
                        GameInput target=input.get();
                        if(target!=null)target.postBack(down);
                    }
                });
            }
            game.setFocusable(true);game.addMouseListener(mouseListener());game.addMouseMotionListener(mouseMotionListener());
            game.canvas.setIgnoreRepaint(true);
            game.canvas.setFocusable(false);
            game.canvas.addMouseListener(mouseListener());
            game.canvas.addMouseMotionListener(mouseMotionListener());
            game.add(game.canvas);
            frame.addWindowListener(new WindowAdapter(){
                @Override public void windowClosing(WindowEvent event){closeRequested();}
                @Override public void windowClosed(WindowEvent event){open=false;}
            });
            frame.addWindowFocusListener(new WindowAdapter(){
                @Override public void windowLostFocus(WindowEvent event){if(pointerDown)releaseAt(lastX,lastY,lastWidth,lastHeight);}
            });
            frame.setVisible(true);
            if(frame.isAutoRequestFocus())game.requestFocusInWindow();
        });
        try{direct=graphics.attachWindow(game.canvas);}
        catch(RuntimeException failure){close();throw failure;}
        if(!direct)onEdtAndWait(()->game.remove(game.canvas));
        StartupTrace.record("desktop_window_opened","surface_width",graphics.width,"surface_height",graphics.height,
            "input","mouse-down/move/up","resize","aspect-preserving-letterbox","presentation",direct?"egl-window":"swing-readback");
    }
    private static void onEdtAndWait(Runnable action){
        if(SwingUtilities.isEventDispatchThread()){action.run();return;}
        try{SwingUtilities.invokeAndWait(action);}catch(Exception failure){throw new IllegalStateException("Cannot create desktop game window",failure);}
    }
    public boolean isOpen(){return open;}
    GamePanel panel(){return game;}
    public void attachInput(GameInput value){input.set(value);}
    public void presentFrame(){
        if(!open)return;
        if(direct){graphics.swapWindow();return;}
        BufferedImage image=graphics.readbackImage();
        SwingUtilities.invokeLater(()->{if(open){game.setFrame(image);game.repaint();}});
    }
    public void showNotice(String message) {
        SwingUtilities.invokeLater(() -> {
            if (open) {
                if(direct){
                    status.setText(message.replace('\n',' '));
                    restoreStatus.restart();
                }else game.showNotice(message);
            }
        });
    }
    /** Ask for a monster name. Cancelled or blank input answers with the initial name, like Android Back. */
    void promptText(String initial,int limit,Consumer<String> done){
        SwingUtilities.invokeLater(()->{
            if(!open)return;
            JTextField field=new JTextField(new PlainDocument(){
                @Override public void insertString(int offset,String text,AttributeSet style)throws BadLocationException{
                    int room=Math.max(0,limit-getLength());
                    super.insertString(offset,text.length()>room?text.substring(0,room):text,style);
                }
            },initial,20);
            field.selectAll();
            JOptionPane pane=new JOptionPane(field,JOptionPane.PLAIN_MESSAGE,JOptionPane.OK_CANCEL_OPTION){
                @Override public void selectInitialValue(){super.selectInitialValue();field.requestFocusInWindow();}
            };
            JDialog dialog=pane.createDialog(frame,"Monster name (up to "+limit+" characters)");
            dialog.setVisible(true);
            dialog.dispose();
            String text=field.getText().trim();
            boolean accepted=Integer.valueOf(JOptionPane.OK_OPTION).equals(pane.getValue())&&!text.isEmpty();
            if(open)done.accept(accepted?text:initial);
        });
    }
    public void updateStatus(String text) {
        SwingUtilities.invokeLater(() -> {
            if (open) {
                latestStatus=text + "   |   Space: Shake   |   Esc: Back";
                if(!restoreStatus.isRunning())status.setText(latestStatus);
            }
        });
    }
    private MouseAdapter mouseListener(){return new MouseAdapter(){
        @Override public void mousePressed(MouseEvent event){
            if(!SwingUtilities.isLeftMouseButton(event))return;
            event=SwingUtilities.convertMouseEvent(event.getComponent(),event,game);
            GameInput target=input.get();if(target==null)return;
            try{
                target.postDown(event.getX(),event.getY(),game.getWidth(),game.getHeight());
                pointerDown=true;remember(event);
            }catch(IllegalArgumentException outside){StartupTrace.record("desktop_input_rejected","kind","down","reason",outside.getMessage());}
        }
        @Override public void mouseReleased(MouseEvent event){
            event=SwingUtilities.convertMouseEvent(event.getComponent(),event,game);
            if(SwingUtilities.isLeftMouseButton(event))releaseAt(event.getX(),event.getY(),game.getWidth(),game.getHeight());
        }
    };}
    private MouseAdapter mouseMotionListener(){return new MouseAdapter(){
        @Override public void mouseDragged(MouseEvent event){
            if(!pointerDown)return;GameInput target=input.get();if(target==null)return;
            event=SwingUtilities.convertMouseEvent(event.getComponent(),event,game);
            try{target.postMove(event.getX(),event.getY(),game.getWidth(),game.getHeight());remember(event);}
            catch(IllegalArgumentException outside){StartupTrace.record("desktop_input_rejected","kind","move","reason",outside.getMessage());}
        }
    };}
    private void releaseAt(int x,int y,int width,int height){
        if(!pointerDown)return;pointerDown=false;GameInput target=input.get();if(target==null)return;
        try{target.postUp(x,y,width,height);remember(x,y,width,height);}
        catch(IllegalArgumentException outside){
            if(lastWidth>0&&lastHeight>0)target.postUp(lastX,lastY,lastWidth,lastHeight);
            StartupTrace.record("desktop_input_release_clamped","reason",outside.getMessage());
        }
    }
    private void remember(MouseEvent event){remember(event.getX(),event.getY(),game.getWidth(),game.getHeight());}
    private void remember(int x,int y,int width,int height){lastX=x;lastY=y;lastWidth=width;lastHeight=height;}
    private void closeRequested(){
        if(!open)return;
        if(pointerDown)releaseAt(lastX,lastY,lastWidth,lastHeight);
        open=false;StartupTrace.record("desktop_window_closed","reason","user");
    }
    @Override public void close(){
        open=false;
        onEdtAndWait(()->{restoreStatus.stop();frame.dispose();});
    }

    static final class GamePanel extends JPanel {
        final Canvas canvas=new Canvas();
        private volatile BufferedImage image;
        private String[] noticeLines = {};
        private final Timer dismissNotice = new Timer(8000, e -> {
            noticeLines = new String[0];
            repaint();
        });
        GamePanel(int width, int height) {
            setLayout(null);
            setBackground(Color.BLACK);
            setPreferredSize(new Dimension(width, height));
            dismissNotice.setRepeats(false);
        }
        @Override public void doLayout(){
            Dimension extent=getPreferredSize();
            canvas.setBounds(GameInput.viewport(getWidth(),getHeight(),extent.width,extent.height));
        }
        void showNotice(String message) {
            noticeLines = message.split("\\R");
            getAccessibleContext().setAccessibleDescription(message);
            dismissNotice.restart();
            repaint();
        }
        void setFrame(BufferedImage value){image=value;}
        @Override protected void paintComponent(Graphics graphics2){
            super.paintComponent(graphics2);BufferedImage current=image;if(current==null)return;
            Graphics2D g=(Graphics2D)graphics2.create();
            try{
                var view=GameInput.viewport(getWidth(),getHeight(),current.getWidth(),current.getHeight());
                int width=view.width,height=view.height,x=view.x,y=view.y;
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g.drawImage(current,x,y,width,height,null);
                if (noticeLines.length > 0) paintNotice(g, x, y, width, height);
            }finally{g.dispose();}
        }
        private void paintNotice(Graphics2D g, int x, int y, int width, int height) {
            int size = Math.max(13, Math.min(23, width / 45));
            g.setFont(getFont().deriveFont(Font.BOLD, (float) size));
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            FontMetrics metrics = g.getFontMetrics();
            int textWidth = 0;
            for (String line : noticeLines) textWidth = Math.max(textWidth, metrics.stringWidth(line));
            if (textWidth > width - 32 && textWidth > 0) {
                g.setFont(g.getFont().deriveFont(Math.max(1f, size * (width - 32f) / textWidth)));
                metrics = g.getFontMetrics();
                textWidth = 0;
                for (String line : noticeLines) textWidth = Math.max(textWidth, metrics.stringWidth(line));
            }
            int boxWidth = textWidth + 24;
            int left = x + (width - boxWidth) / 2;
            int top = y + height / 8;
            g.setColor(new Color(20, 34, 47, 245));
            g.fillRoundRect(left, top, boxWidth, metrics.getHeight() * noticeLines.length + 16, 16, 16);
            g.setColor(Color.WHITE);
            int baseline = top + 8 + metrics.getAscent();
            for (String line : noticeLines) {
                g.drawString(line, x + (width - metrics.stringWidth(line)) / 2, baseline);
                baseline += metrics.getHeight();
            }
        }
    }
}
