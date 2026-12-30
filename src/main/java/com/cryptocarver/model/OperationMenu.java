package com.cryptocarver.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The operations of each section, in the order the side menu and the menu bar list them. */
public final class OperationMenu {
    /** The export buttons are on the page of recent operations: two entries for one page would be one too many. */
    private static final String EXPORT_HISTORY = "op_hist_export";
    private static final String ATALLA = "op_keys_atalla_akb";
    /** They are of Payments, and also of who looks for them among the symmetric keys. */
    private static final List<String> ALSO_SYMMETRIC_KEYS = List.of("op_pay_thales_lmk", "op_pay_thales_key_block", ATALLA);

    /** @param key text key of the name of the group, or {@code null} for the operations that hang from the section */
    public record Group(String key, List<OperationDescriptor> operations) { }

    private OperationMenu() { }

    /** @param sectionKey text key of the section, as in {@link MenuPlace#sectionKey()} */
    public static List<Group> of(String sectionKey) {
        Map<String, List<OperationDescriptor>> groups = new LinkedHashMap<>();
        boolean keys = "nav.keys".equals(sectionKey);
        if (keys) List.of(MenuPlace.SYMMETRIC_KEYS, MenuPlace.ASYMMETRIC_KEYS, MenuPlace.KEY_TOOLS)
                .forEach(group -> groups.put(group, new ArrayList<>()));
        for (OperationDescriptor operation : OperationRegistry.getInstance().getAll()) {
            MenuPlace place = MenuPlace.of(operation);
            if (place == null || !listedIn(sectionKey, operation, place)) continue;
            if (EXPORT_HISTORY.equals(operation.getId()) || ATALLA.equals(operation.getId())) continue;
            groups.computeIfAbsent(place.groupKey(), key -> new ArrayList<>()).add(operation);
        }
        if (keys) ALSO_SYMMETRIC_KEYS.forEach(id -> OperationRegistry.getInstance().getById(id)
                .ifPresent(groups.get(MenuPlace.SYMMETRIC_KEYS)::add));
        List<Group> listed = new ArrayList<>();
        groups.forEach((key, operations) -> listed.add(new Group(key, List.copyOf(operations))));
        return listed;
    }

    /** The process designer has a section of its own and is also one of the generic operations. */
    private static boolean listedIn(String sectionKey, OperationDescriptor operation, MenuPlace place) {
        return place.sectionKey().equals(sectionKey)
                || "nav.generic".equals(sectionKey) && "Generic".equals(operation.getCategory());
    }
}
