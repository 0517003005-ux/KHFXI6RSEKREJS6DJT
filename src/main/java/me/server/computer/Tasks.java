package me.server.computer;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/** Makes the tasks: emails and programs come from config.yml, spreadsheets are made up on the spot. */
final class Tasks {

    private static final String[] ITEMS = {"Apples", "Pencils", "Chairs", "Lamps", "Boxes", "Cables", "Folders",
            "Staplers", "Notebooks", "Monitors", "Keyboards", "Printers"};

    private final OfficeComputers plugin;
    private final Random rnd = new Random();
    private List<Map<?, ?>> emails = List.of();
    private List<Map<?, ?>> programs = List.of();

    Tasks(OfficeComputers plugin) {
        this.plugin = plugin;
        reload();
    }

    void reload() {
        emails = plugin.getConfig().getMapList("emails");
        programs = plugin.getConfig().getMapList("programs");
    }

    Question next(ComputerMenu.Kind kind) {
        return switch (kind) {
            case EMAIL -> emails.isEmpty() ? sheet() : email();
            case PROGRAM -> programs.isEmpty() ? sheet() : program();
            default -> sheet();
        };
    }

    // ------------------------------------------------------------- config helpers

    private static String str(Map<?, ?> m, String key, String def) {
        Object o = m.get(key);
        return o == null ? def : String.valueOf(o);
    }

    private static List<String> strings(Map<?, ?> m, String key) {
        List<String> out = new ArrayList<>();
        if (m.get(key) instanceof List<?> list) for (Object o : list) out.add(String.valueOf(o));
        return out;
    }

    private static int integer(Map<?, ?> m, String key, int def) {
        return m.get(key) instanceof Number n ? n.intValue() : def;
    }

    /** Shuffles the options, keeps at most four, and works out where the right answer ended up. */
    private Question make(String title, List<String> lines, String prompt, List<String> options, int correct) {
        if (correct < 0 || correct >= options.size()) correct = 0;
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < options.size(); i++) order.add(i);
        Collections.shuffle(order, rnd);

        List<Integer> kept = new ArrayList<>();
        kept.add(correct);
        for (int idx : order) if (idx != correct && kept.size() < 4) kept.add(idx);
        Collections.shuffle(kept, rnd);

        List<String> shuffled = new ArrayList<>();
        int newCorrect = 0;
        for (int i = 0; i < kept.size(); i++) {
            shuffled.add(options.get(kept.get(i)));
            if (kept.get(i) == correct) newCorrect = i;
        }
        return new Question(title, lines, prompt, shuffled, newCorrect);
    }

    // --------------------------------------------------------------------- email

    private Question email() {
        Map<?, ?> m = emails.get(rnd.nextInt(emails.size()));
        List<String> options = strings(m, "options");
        if (options.size() < 2) return sheet();
        List<String> lines = new ArrayList<>();
        lines.add("From: " + str(m, "from", "Unknown"));
        lines.add("Subject: " + str(m, "subject", "(no subject)"));
        lines.add("");
        lines.addAll(ComputerMenu.wrap(str(m, "body", ""), 38));
        return make("Email", lines, "Choose the best reply:", options, integer(m, "correct", 0));
    }

    // ------------------------------------------------------------------- program

    private Question program() {
        Map<?, ?> m = programs.get(rnd.nextInt(programs.size()));
        List<String> options = strings(m, "options");
        if (options.size() < 2) return sheet();
        List<String> lines = new ArrayList<>();
        lines.add(str(m, "title", "Program") + " (" + str(m, "language", "code") + ")");
        lines.add("");
        int n = 1;
        for (String code : strings(m, "code")) lines.add((n++) + " | " + code);
        return make("Fix the program", lines, str(m, "question", "What is the bug?"), options,
                integer(m, "correct", 0));
    }

    // --------------------------------------------------------------- spreadsheet

    private Question sheet() {
        List<String> names = new ArrayList<>(List.of(ITEMS));
        Collections.shuffle(names, rnd);
        return switch (rnd.nextInt(3)) {
            case 0 -> sheetTotal(names);
            case 1 -> sheetHighest(names);
            default -> sheetAverage(names);
        };
    }

    private List<String> table(List<String> names, int[] vals) {
        List<String> lines = new ArrayList<>();
        lines.add("Item: Quantity");
        lines.add("");
        for (int i = 0; i < vals.length; i++) lines.add(names.get(i) + ": " + vals[i]);
        return lines;
    }

    /** A number question: the right answer plus three wrong numbers close to it. */
    private Question numeric(String prompt, List<String> lines, int correct, int spread) {
        Set<Integer> opts = new LinkedHashSet<>();
        opts.add(correct);
        int guard = 0;
        while (opts.size() < 4 && guard++ < 200) {
            int delta = 1 + rnd.nextInt(spread);
            int v = rnd.nextBoolean() ? correct + delta : correct - delta;
            if (v > 0) opts.add(v);
        }
        List<String> options = new ArrayList<>();
        for (int v : opts) options.add(String.valueOf(v));
        return make("Spreadsheet", lines, prompt, options, 0);   // the right answer was added first
    }

    private Question sheetTotal(List<String> names) {
        int[] vals = new int[5];
        int sum = 0;
        for (int i = 0; i < vals.length; i++) {
            vals[i] = 5 + rnd.nextInt(36);
            sum += vals[i];
        }
        return numeric("What is the total quantity?", table(names, vals), sum, 9);
    }

    private Question sheetAverage(List<String> names) {
        int[] vals = new int[4];
        int sum;
        do {
            sum = 0;
            for (int i = 0; i < vals.length; i++) {
                vals[i] = 4 + rnd.nextInt(37);
                sum += vals[i];
            }
        } while (sum % vals.length != 0);
        return numeric("What is the average quantity?", table(names, vals), sum / vals.length, 6);
    }

    private Question sheetHighest(List<String> names) {
        int[] vals = new int[5];
        Set<Integer> used = new HashSet<>();
        for (int i = 0; i < vals.length; i++) {
            int v;
            do { v = 5 + rnd.nextInt(56); } while (!used.add(v));
            vals[i] = v;
        }
        int best = 0;
        for (int i = 1; i < vals.length; i++) if (vals[i] > vals[best]) best = i;
        List<String> options = new ArrayList<>();
        options.add(names.get(best));
        for (int i = 0; i < vals.length && options.size() < 4; i++) if (i != best) options.add(names.get(i));
        return make("Spreadsheet", table(names, vals), "Which item has the highest quantity?", options, 0);
    }
}
