package monsterlife;

import com.github.unidbg.Emulator;
import com.github.unidbg.Module;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/** Keep every eligible individual in the original, species-ordered combat list. */
final class CombatRoster {
    static final String LIST =
        "_ZN4game12flashNatives11monsterList20NativeGetMonsterListERKN7gameswf12FunctionCallE";
    private static final String FINGERPRINT =
        "a32fa42d220679efbd6ef58fd2fe6561e12bb4232add224fe3a4b4fbc83aa51d";

    private CombatRoster() {}

    static void install(Emulator<?> emulator, Module game) throws NoSuchAlgorithmException {
        var symbol = game.findSymbolByName(LIST, false);
        if (symbol == null) {
            StartupTrace.record("combat_roster_skipped", "reason", "missing symbol");
            return;
        }
        long entry = symbol.getAddress();
        var backend = emulator.getBackend();
        byte[] body = backend.mem_read(entry, 1368);
        byte[] hash = MessageDigest.getInstance("SHA-256").digest(body);
        if (!HexFormat.of().formatHex(hash).equals(FINGERPRINT)) {
            StartupTrace.record("combat_roster_skipped", "reason", "unknown function layout");
            return;
        }
        editLoop(ByteBuffer.wrap(body).order(ByteOrder.LITTLE_ENDIAN));
        backend.mem_write(entry + 0x1f0, java.util.Arrays.copyOfRange(body, 0x1f0, 0x254));
        StartupTrace.record("combat_roster_installed", "selection", "individual");
    }

    static void editLoop(ByteBuffer code) {
        // The stock loop joins a shop species to the first matching ranch instance.
        // Test each match for maturity, then continue the same tree traversal.
        int nextInstance = 0x1f4;
        int checkEvolution = 0x210;
        int releaseSpecies = 0x254;
        code.putInt(0x1f0, branch(0x0a, 0x1f0, checkEvolution)); // BEQ (match)
        // Only an empty or exhausted tree reaches this block. Move the original
        // string load here so the species key stays live across all matches.
        code.putInt(0x208, code.getInt(0x250));
        code.putInt(0x20c, branch(0xea, 0x20c, releaseSpecies));
        code.putInt(0x21c, branch(0x9a, 0x21c, nextInstance)); // BLS (egg or baby)
        // Both vector append paths converge here, including reallocation.
        code.putInt(0x250, branch(0xea, 0x250, nextInstance));
    }

    private static int branch(int opcode, int from, int to) {
        return (opcode << 24) | (((to - from - 8) >> 2) & 0x00ffffff);
    }
}
