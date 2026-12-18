package monsterlife;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.junit.jupiter.api.Test;

class CombatRosterTest {
    @Test void continuesAfterBothYoungAndListedMonstersAndReleasesTheKeyAtEnd() {
        var code = ByteBuffer.allocate(1368).order(ByteOrder.LITTLE_ENDIAN);
        int loadSpeciesString = 0xe59d4060;
        code.putInt(0x250, loadSpeciesString);
        CombatRoster.editLoop(code);

        assertTrue(LocalRandomVisit.branchesTo(code.getInt(0x1f0), 0x0a, 0x1f0, 0x210));
        assertTrue(LocalRandomVisit.branchesTo(code.getInt(0x21c), 0x9a, 0x21c, 0x1f4));
        assertTrue(LocalRandomVisit.branchesTo(code.getInt(0x250), 0xea, 0x250, 0x1f4));
        assertEquals(loadSpeciesString, code.getInt(0x208));
        assertTrue(LocalRandomVisit.branchesTo(code.getInt(0x20c), 0xea, 0x20c, 0x254));
    }
}
