package com.translaator.app;
import org.junit.Test;
import static org.junit.Assert.*;
public class SlangTest {
    @Test public void manglish(){assertEquals("Later where to eat?",Slang.normalize("Later makan where ah?"));assertEquals("Can",Slang.normalize("Can lah"));assertEquals("please pack takeaway food",Slang.normalize("pls tapau"));}
    @Test public void workplace(){
        assertEquals("just now the truck entered the wrong construction site",Slang.normalize("Tadi lorry masuk wrong site"));
        assertEquals("not enough staff today",Slang.normalize("Tak cukup manpower today"));
        assertEquals("the crane is broken and cannot operate",Slang.normalize("Crane rosak, cannot jalan"));
        assertEquals("the boss told us to stand by for now",Slang.normalize("Boss suruh standby dulu"));
        assertEquals("involved in an incident with a crane",Slang.normalize("kena crane"));
        assertTrue(Slang.mixedHint("Tadi lorry masuk wrong site"));
        assertEquals("not arrived yet",Slang.normalize("belum sampai"));
    }
    @Test public void respectsBoundaries(){assertEquals("restaurant",Slang.normalize("restaurant"));assertEquals("boiler",Slang.normalize("boiler"));assertTrue(Slang.mixedHint("Bro, makan later"));assertFalse(Slang.mixedHint("Selamat pagi semua"));}
}
