package com.cryptocarver.model;

import com.cryptocarver.ui.UiNavigationRegistry;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OperationMenuTest {
    private static final List<String> SECTIONS = OperationRegistry.getInstance().getAll().stream().map(MenuPlace::of)
            .filter(java.util.Objects::nonNull).map(MenuPlace::sectionKey).distinct().toList();

    /** The blocks of payment HSM are also among the symmetric keys, on purpose. */
    @Test
    void eachOperationIsListedOnce() {
        Map<String, Integer> times = new TreeMap<>();
        for (String section : SECTIONS) {
            OperationMenu.of(section).forEach(group -> group.operations().forEach(operation -> times.merge(operation.getId(), 1, Integer::sum)));
        }
        TreeSet<String> repeated = new TreeSet<>();
        times.forEach((id, count) -> { if (count > 1) repeated.add(id); });
        assertEquals(new TreeSet<>(List.of("op_pay_thales_key_block", "op_pay_thales_lmk")), repeated);
        assertEquals(1, times.get("op_gen_process_designer"));
        assertEquals(1, times.get("op_hist_recent"));
    }

    /** The name that is not listed still opens its page, and who searches for it finds the one that is. */
    @Test
    void exportingTheHistoryIsInItsPage() {
        OperationRegistry registry = OperationRegistry.getInstance();
        OperationDescriptor export = registry.getById("op_hist_export").orElseThrow();
        OperationDescriptor recent = registry.getById("op_hist_recent").orElseThrow();
        assertTrue(OperationMenu.isOtherName(export));
        assertEquals(List.of("op_hist_export"), registry.getAll().stream().filter(OperationMenu::isOtherName).map(OperationDescriptor::getId).toList());
        assertEquals(UiNavigationRegistry.resolve(recent.getNavigationPath()).orElseThrow().module(),
                UiNavigationRegistry.resolve(export.getNavigationPath()).orElseThrow().module());
        for (String query : List.of("exportar histórico", "exportar historial", "export history")) {
            assertTrue(registry.search(query).contains(recent), query);
        }
    }
}
