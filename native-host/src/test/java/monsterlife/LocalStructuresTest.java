package monsterlife;
import java.util.Set;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LocalStructuresTest {
    @Test void onlyVerifiedBuildings() {
        var items = LocalStructures.ITEMS;
        assertEquals(12, items.size());
        assertEquals(12L, items.values().stream().map(LocalStructures.Item::name).distinct().count());
        for (var e : items.entrySet()) {
            var p = e.getValue();
            assertTrue(LocalStructures.matches(e.getKey(),"MKpack_DLC4",p.coins(),p.crystals(),p.stones()));
            assertFalse(LocalStructures.matches(e.getKey(),"MKpack_DLC5",p.coins(),p.crystals(),p.stones()));
            assertFalse(LocalStructures.matches(e.getKey(),"MKpack_DLC4",p.coins()+1,p.crystals(),p.stones()));
        }
        assertFalse(LocalStructures.matches("7855e95c-b793-4c97-8a8c-1a14d0b58b14","MKpack_DLC4",0,0,6000));
        assertFalse(LocalStructures.matches("d531b579-4938-4460-9063-b43a24803d08","MKpack_DLC4",0,5000,0));
        assertFalse(LocalStructures.matches(null,"MKpack_DLC4",0,0,0));
    }
    @Test void requiresBothExactInputs() {
        String a="d11c2ed3512496a0ba7e4cb961aa6032d86b162aeb1f465b8073ec3b20d6c1dc";
        String b="35ce584e9e6e659702bcc91f39bcea7d91a9ed02b918572b6c575710575bdddf";
        assertTrue(LocalStructures.supported(a,b));
        assertFalse(LocalStructures.supported(a,""));
        assertFalse(LocalStructures.supported("",b));
        assertFalse(LocalStructures.supported(b,a));
    }
    @Test void preservesStoneCosts() {
        assertEquals(Set.of("ferris_wheel","pinata","indian_camp"),LocalStructures.ITEMS.values().stream()
            .filter(i->i.stones()>0).map(LocalStructures.Item::name).collect(java.util.stream.Collectors.toSet()));
        assertTrue(LocalStructures.matches("69295c39-19a7-42c3-bc1c-3f0d14c640d5","MKpack_DLC4",0,0,1800));
        assertTrue(LocalStructures.matches("8466b448-47c4-4e5a-8295-e0458cdb283f","MKpack_DLC4",0,0,1000));
        assertTrue(LocalStructures.matches("f2bebd98-7af3-4465-8f4f-436893b58ff8","MKpack_DLC4",0,0,1000));
    }
}
