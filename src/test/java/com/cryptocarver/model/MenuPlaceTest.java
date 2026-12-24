package com.cryptocarver.model;

import com.cryptocarver.service.I18nService;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The side menu and the path above the page take their names from here. */
class MenuPlaceTest {
    @Test
    void everyOperationHasAPlaceWithANameInBothLanguages() {
        for (Locale locale : List.of(Locale.ENGLISH, Locale.forLanguageTag("es"))) {
            ResourceBundle texts = ResourceBundle.getBundle(I18nService.BUNDLE_BASE_NAME, locale);
            for (OperationDescriptor operation : OperationRegistry.getInstance().getAll()) {
                MenuPlace place = MenuPlace.of(operation);
                assertNotNull(place, operation.getId());
                assertTrue(texts.containsKey(place.sectionKey()), place.sectionKey());
                if (place.groupKey() != null) assertTrue(texts.containsKey(place.groupKey()), place.groupKey());
            }
        }
    }

    @Test
    void theKeysAreInThreeGroupsAndEachLeadsToOneOfItsOperations() {
        assertEquals(MenuPlace.ASYMMETRIC_KEYS, place("op_keys_rsa").groupKey());
        assertEquals(MenuPlace.KEY_TOOLS, place("op_keys_icsf_compare").groupKey());
        assertEquals(MenuPlace.SYMMETRIC_KEYS, place("op_keys_tr31").groupKey());
        assertEquals("nav.processDesigner", place("op_gen_process_designer").sectionKey());
        for (String group : List.of(MenuPlace.SYMMETRIC_KEYS, MenuPlace.ASYMMETRIC_KEYS, MenuPlace.KEY_TOOLS)) {
            assertEquals(group, MenuPlace.of(MenuPlace.firstOf(group)).groupKey());
        }
    }

    private static MenuPlace place(String id) { return MenuPlace.of(OperationRegistry.getInstance().getById(id).orElseThrow()); }
}
