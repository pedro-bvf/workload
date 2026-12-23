package pt.workload.integration;

import java.util.*;

public final class Collaborators {
    private Collaborators() {}

    public static Set<String> select(String username, String usernames) {
        if (!username.isBlank() && !usernames.isBlank()) {
            throw new IllegalArgumentException("Usa apenas workload.user ou workload.users");
        }
        var names = new LinkedHashSet<String>();
        String selected = usernames.isBlank() ? username : usernames;
        if (selected.isBlank()) return names;
        for (String item : selected.split(",", -1)) {
            String name = item.strip().toLowerCase(Locale.ROOT);
            if (!name.matches("[a-z0-9_][a-z0-9_.-]{0,254}")) {
                throw new IllegalArgumentException("Username inválido na lista de colaboradores");
            }
            names.add(name);
        }
        return names;
    }
}
