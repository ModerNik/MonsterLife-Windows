package monsterlife;

import com.github.unidbg.Emulator;
import com.github.unidbg.Module;
import com.github.unidbg.pointer.UnidbgPointer;
import java.nio.file.Path;
import java.util.*;

/** This particular Android build ships the camping structures in its base archive.
 * Resolve only those catalog dependencies. Never report a downloaded pack, alter
 * pack state, change a payment or persist a catalog edit in the user's files. */
final class LocalStructures {
    static final String PACK = "MKpack_DLC4";
    // These exact archives contain all 58 camping resources and 12 shop icons.
    private static final String MAIN = "d11c2ed3512496a0ba7e4cb961aa6032d86b162aeb1f465b8073ec3b20d6c1dc";
    private static final String PATCH = "35ce584e9e6e659702bcc91f39bcea7d91a9ed02b918572b6c575710575bdddf";
    record Item(String name, int coins, int crystals, int stones) {}
    static final Map<String,Item> ITEMS = Map.ofEntries(
        Map.entry("69295c39-19a7-42c3-bc1c-3f0d14c640d5", new Item("ferris_wheel", 0, 0, 1800)),
        Map.entry("0455c9db-500a-4785-bd99-297575581ae8", new Item("goldmine", 9000, 0, 0)),
        Map.entry("1958992f-5668-43e0-ac78-7c5577dad2e8", new Item("pet_zoo", 3200, 0, 0)),
        Map.entry("71a0c5a3-17a4-438c-b128-784824cf576d", new Item("western_minigolf", 21000, 0, 0)),
        Map.entry("d88ea720-ecdf-4d2d-acd3-50f5984b1cb8", new Item("barrel_shower", 5000, 0, 0)),
        Map.entry("0db5cc3d-67b2-4f8b-bd80-912ec41b3948", new Item("bee_hive", 5000, 0, 0)),
        Map.entry("f2bebd98-7af3-4465-8f4f-436893b58ff8", new Item("pinata", 0, 0, 1000)),
        Map.entry("b6cd11f7-326a-4aba-ac79-6b28feeac3ef", new Item("hammer_game", 0, 100, 0)),
        Map.entry("dd3f541d-f3ee-4b91-9675-89884853f92e", new Item("ropebridge_kingdom", 8000, 0, 0)),
        Map.entry("8466b448-47c4-4e5a-8295-e0458cdb283f", new Item("indian_camp", 0, 0, 1000)),
        Map.entry("5993786b-e95b-42fb-936d-66f51e609956", new Item("geyser_land", 8000, 0, 0)),
        Map.entry("32f54a74-f8b7-4fc2-8ff6-2233b322fa32", new Item("flower_marsh", 0, 100, 0))
    );
    private static final int PRODUCT = 24, DEPENDENCY = 0x4c;
    private final Emulator<?> emulator;
    private final Module module;
    private long lastShop, lastRoot;
    private boolean applied;

    static boolean supported(String main, String patch) {
        return MAIN.equals(main) && PATCH.equals(patch);
    }

    static LocalStructures open(Path project, Emulator<?> emulator, Module module) {
        if (Boolean.getBoolean("monsterlife.disableLocalStructures")) return null;
        var payload = project.resolve("original/agmod/payload");
        try {
            if (supported(NativeHost.sha(payload.resolve("main.111.com.gameloft.android.ANMP.GloftMKHM.obb")),
                    NativeHost.sha(payload.resolve("patch.1159.com.gameloft.android.ANMP.GloftMKHM.obb"))))
                return new LocalStructures(emulator, module);
        } catch (Exception ex) {
            StartupTrace.record("local_structures_unavailable", "reason", ex.getClass().getSimpleName());
            return null;
        }
        StartupTrace.record("local_structures_unavailable", "reason", "unsupported archives");
        return null;
    }
    private LocalStructures(Emulator<?> emulator, Module module) {
        this.emulator = emulator;
        this.module = module;
    }
    private static String string(com.sun.jna.Pointer value) {
        var p = value.getPointer(0);
        if (p == null) return null;
        int n = p.getInt(-12);
        if (n < 0 || n > 96 || p.getByte(n) != 0) return null;
        return p.getString(0);
    }
    static boolean matches(String id, String pack, int coins, int crystals, int stones) {
        Item item = id == null ? null : ITEMS.get(id);
        return item != null && PACK.equals(pack) && item.coins == coins
            && item.crystals == crystals && item.stones == stones;
    }
    private int call(long offset, Object... args) {
        int result = module.callFunction(emulator, offset, args).intValue();
        NativeHost.ensureReturned(emulator, "local structure catalog");
        return result;
    }
    void afterFrame(int frame) {
        if (frame < 120 || frame % (applied ? 300 : 30) != 0) return;
        var game = UnidbgPointer.pointer(emulator, Integer.toUnsignedLong(call(0x2f7ed4)));
        if (game == null) return;
        var shop = game.getPointer(0x17578);
        if (shop == null) return;
        var root = shop.getPointer(8);
        if (root == null || (lastShop == shop.peer && lastRoot == root.peer && applied)) return;
        // Examine the native product map only between frames, never in a loader callback.
        var pending = new ArrayDeque<UnidbgPointer>();
        var seen = new HashSet<Long>();
        var found = new LinkedHashMap<String,UnidbgPointer>();
        UnidbgPointer baseProduct = null;
        pending.add(root);
        while (!pending.isEmpty()) {
            var node = pending.remove();
            if (!seen.add(node.peer) || seen.size() > 2048) return;
            for (int i : new int[]{8,12}) {
                var child = node.getPointer(i);
                if (child != null) pending.add(child);
            }
            var product = (UnidbgPointer) node.share(PRODUCT);
            String id = string(node.share(16));
            if (id == null || !id.equals(string(product.share(8)))) return;
            String pack = string(product.share(DEPENDENCY));
            if ("".equals(pack)) baseProduct = product;
            if (!ITEMS.containsKey(id)) continue;
            if (!"".equals(pack) && !matches(id,pack,product.getInt(48),product.getInt(40),product.getInt(44))) return;
            found.put(id,product);
        }
        if (baseProduct == null || found.size() != ITEMS.size() || call(0x30a1c8,game,baseProduct) != 1) return;
        int mapped = 0;
        for (var entry : found.entrySet()) {
            var product = entry.getValue();
            if (call(0x30a1c8,game,product) != 0) continue;
            // The normal catalog represents a base-archive dependency with the
            // empty guest std::string. Use its assignment operator for refcounts.
            call(0xf13c74,product.share(DEPENDENCY),baseProduct.share(DEPENDENCY));
            if (call(0x30a1c8,game,product) != 1) throw new IllegalStateException("Base asset lookup failed");
            mapped++;
        }
        lastShop = shop.peer;
        lastRoot = root.peer;
        applied = true;
        StartupTrace.record("local_structures_resolved","frame",frame,"verified",found.size(),"mapped",mapped);
    }
}
