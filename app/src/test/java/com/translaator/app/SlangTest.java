package com.translaator.app;
import org.junit.Test;
import static org.junit.Assert.*;
public class SlangTest {
    @Test public void manglish(){assertEquals("Later where to eat?",Slang.normalize("Later makan where ah?"));assertEquals("Can",Slang.normalize("Can lah"));assertEquals("please pack takeaway food",Slang.normalize("pls tapau"));}
    @Test public void respectsBoundaries(){assertEquals("restaurant",Slang.normalize("restaurant"));assertEquals("boiler",Slang.normalize("boiler"));assertTrue(Slang.mixedHint("Bro, makan later"));assertFalse(Slang.mixedHint("Selamat pagi semua"));}
}
