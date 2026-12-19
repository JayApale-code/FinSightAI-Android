package com.finsightai.web.nav;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.HashSet;
import java.util.Set;

public class FloatingMenuHelperTest {

    @Test
    public void floatingMenuHasExactElevenUniqueModules() {
        FloatingMenuHelper.MenuDestination[] items = FloatingMenuHelper.MenuDestination.values();
        assertEquals(11, items.length);

        Set<String> titles = new HashSet<>();
        for (FloatingMenuHelper.MenuDestination item : items) {
            titles.add(item.title);
        }
        assertEquals(11, titles.size());
    }
}
