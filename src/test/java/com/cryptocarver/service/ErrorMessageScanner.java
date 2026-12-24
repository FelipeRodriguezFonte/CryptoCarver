package com.cryptocarver.service;

import com.sun.source.tree.AssignmentTree;
import com.sun.source.tree.BinaryTree;
import com.sun.source.tree.CaseTree;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.ConditionalExpressionTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.LiteralTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.NewClassTree;
import com.sun.source.tree.ParenthesizedTree;
import com.sun.source.tree.SwitchExpressionTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.VariableTree;
import com.sun.source.tree.YieldTree;
import com.sun.source.util.JavacTask;
import com.sun.source.util.TreeScanner;

import javax.tools.JavaCompiler;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Reads from the source code every error text it can raise: what the exceptions say and what is handed to the error
 * banner, to a warning or to a label. A part that is only known when it happens comes out as a slot, {@code "Unsupported mode: {0}"}. A method that
 * receives the message, or the name that goes in it, is followed to its callers.
 */
final class ErrorMessageScanner {
    /** Where a message ends up besides an exception. */
    private static final Set<String> SINKS = Set.of("showError", "noResult", "showValidation", "showAlert",
            "ErrorWords.localize", "dialogs.warning", "dialogs.error", "dialogService.warning", "dialogService.error");
    private static final char SLOT = '\uE000';
    private static final char PARAMETER = '\uE100';
    private static final Pattern FORMAT = Pattern.compile("%(?:\\d+\\$)?[-#+ 0,(]*\\d*(?:\\.\\d+)?[a-zA-Z]");
    private static final Pattern SENTENCE = Pattern.compile("(?s).*\\p{L}{2,}.*\\s.*");

    /** Message to the files that raise it, and name of a field to the files that give it. */
    final Map<String, Set<String>> messages = new TreeMap<>();
    final Map<String, Set<String>> names = new TreeMap<>();

    private final List<Unit> units = new ArrayList<>();
    /** "Class.method/arity" to the positions that carry a whole message, or the name of a field. */
    private final Map<String, Set<Integer>> messageParameters = new HashMap<>();
    private final Map<String, Set<Integer>> nameParameters = new HashMap<>();

    private record Unit(String file, CompilationUnitTree tree, Map<String, ExpressionTree> constants) { }

    static ErrorMessageScanner scan(Path root, Predicate<String> included) throws IOException {
        ErrorMessageScanner scanner = new ErrorMessageScanner();
        scanner.parse(root, included);
        int before;
        do {
            before = scanner.flows();
            for (Unit unit : scanner.units) scanner.new Reader(unit).scan(unit.tree, null);
        } while (scanner.flows() != before);
        return scanner;
    }

    private int flows() {
        return Stream.concat(messageParameters.values().stream(), nameParameters.values().stream())
                .mapToInt(Set::size).sum();
    }

    private void parse(Path root, Predicate<String> included) throws IOException {
        List<Path> files;
        try (Stream<Path> found = Files.walk(root)) {
            files = found.filter(path -> path.toString().endsWith(".java")
                    && included.test(name(root, path))).sorted().toList();
        }
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        try (StandardJavaFileManager manager = compiler.getStandardFileManager(null, null, StandardCharsets.UTF_8)) {
            for (Path file : files) {
                JavacTask task = (JavacTask) compiler.getTask(null, manager, problem -> { }, List.of("-proc:none"), null,
                        manager.getJavaFileObjects(file));
                for (CompilationUnitTree tree : task.parse()) units.add(new Unit(name(root, file), tree, constants(tree)));
            }
        }
    }

    private static String name(Path root, Path file) {
        return root.relativize(file).toString().replace('\\', '/');
    }

    private static Map<String, ExpressionTree> constants(CompilationUnitTree tree) {
        Map<String, ExpressionTree> constants = new HashMap<>();
        new TreeScanner<Void, Void>() {
            @Override
            public Void visitClass(ClassTree type, Void unused) {
                for (Tree member : type.getMembers()) {
                    if (member instanceof VariableTree field && field.getInitializer() != null
                            && "String".equals(String.valueOf(field.getType()))) {
                        constants.put(field.getName().toString(), field.getInitializer());
                    }
                }
                return super.visitClass(type, unused);
            }
        }.scan(tree, null);
        return constants;
    }

    /** Walks one file knowing the class and the method it is in. */
    private final class Reader extends TreeScanner<Void, Void> {
        private final Unit unit;
        private String type = "";
        private MethodTree method;
        private Map<String, List<ExpressionTree>> locals = Map.of();
        private int depth;

        Reader(Unit unit) { this.unit = unit; }

        @Override
        public Void visitClass(ClassTree tree, Void unused) {
            String outer = type;
            if (!tree.getSimpleName().isEmpty()) type = tree.getSimpleName().toString();
            super.visitClass(tree, unused);
            type = outer;
            return null;
        }

        @Override
        public Void visitMethod(MethodTree tree, Void unused) {
            MethodTree outer = method;
            Map<String, List<ExpressionTree>> outerLocals = locals;
            method = tree;
            locals = assigned(tree);
            super.visitMethod(tree, unused);
            method = outer;
            locals = outerLocals;
            return null;
        }

        @Override
        public Void visitNewClass(NewClassTree tree, Void unused) {
            String name = simpleName(tree.getIdentifier());
            if (name.endsWith("Exception") || name.endsWith("Error")) tree.getArguments().forEach(this::message);
            else follow(name + ".<init>/" + tree.getArguments().size(), tree.getArguments());
            return super.visitNewClass(tree, unused);
        }

        @Override
        public Void visitMethodInvocation(MethodInvocationTree tree, Void unused) {
            ExpressionTree target = tree.getMethodSelect();
            String name = target instanceof MemberSelectTree select ? select.getIdentifier().toString() : target.toString();
            String owner = target instanceof MemberSelectTree select ? simpleName(select.getExpression()) : type;
            if (SINKS.contains(name) || SINKS.contains(owner + "." + name)) tree.getArguments().forEach(this::message);
            else if (name.equals("super") && type.endsWith("Exception")) tree.getArguments().forEach(this::message);
            else follow((owner.equals("this") ? type : owner) + "." + name + "/" + tree.getArguments().size(), tree.getArguments());
            return super.visitMethodInvocation(tree, unused);
        }

        private void follow(String call, List<? extends ExpressionTree> arguments) {
            for (int index : Set.copyOf(messageParameters.getOrDefault(call, Set.of()))) message(arguments.get(index));
            for (int index : Set.copyOf(nameParameters.getOrDefault(call, Set.of()))) {
                for (String text : texts(arguments.get(index))) {
                    if (text.length() == 1 && text.charAt(0) >= PARAMETER) carries(nameParameters, text.charAt(0) - PARAMETER);
                    else if (!text.isBlank() && text.chars().noneMatch(ErrorMessageScanner::isSlot)) add(names, text);
                }
            }
        }

        private void message(ExpressionTree argument) {
            for (String text : texts(argument)) {
                if (text.length() == 1 && text.charAt(0) >= PARAMETER && text.charAt(0) < PARAMETER + 64) {
                    carries(messageParameters, text.charAt(0) - PARAMETER);
                    continue;
                }
                if (!SENTENCE.matcher(text).matches()) continue;
                text.chars().filter(letter -> letter >= PARAMETER && letter < PARAMETER + 64)
                        .forEach(letter -> carries(nameParameters, letter - PARAMETER));
                add(messages, slots(text));
            }
        }

        private void carries(Map<String, Set<Integer>> flow, int index) {
            String name = method.getName().contentEquals("<init>") ? "<init>" : method.getName().toString();
            flow.computeIfAbsent(type + "." + name + "/" + method.getParameters().size(), key -> new TreeSet<>()).add(index);
        }

        private void add(Map<String, Set<String>> found, String text) {
            found.computeIfAbsent(text, key -> new TreeSet<>()).add(unit.file);
        }

        /** Everything the expression can say. */
        private Set<String> texts(ExpressionTree tree) {
            if (depth > 12) return Set.of(String.valueOf(SLOT));
            depth++;
            try {
                return read(tree);
            } finally {
                depth--;
            }
        }

        private Set<String> read(ExpressionTree tree) {
            Set<String> found = new LinkedHashSet<>();
            if (tree instanceof LiteralTree literal) {
                found.add(literal.getValue() == null ? "" : String.valueOf(literal.getValue()));
            } else if (tree instanceof ParenthesizedTree inner) {
                return texts(inner.getExpression());
            } else if (tree instanceof BinaryTree sum && sum.getKind() == Tree.Kind.PLUS && !isNumber(sum)) {
                for (String left : texts(sum.getLeftOperand())) {
                    for (String right : texts(sum.getRightOperand())) if (found.size() < 64) found.add(left + right);
                }
            } else if (tree instanceof ConditionalExpressionTree choice) {
                found.addAll(texts(choice.getTrueExpression()));
                found.addAll(texts(choice.getFalseExpression()));
            } else if (tree instanceof SwitchExpressionTree choice) {
                for (CaseTree option : choice.getCases()) {
                    if (option.getBody() instanceof ExpressionTree value) found.addAll(texts(value));
                    else new TreeScanner<Void, Void>() {
                        @Override
                        public Void visitYield(YieldTree yield, Void unused) {
                            found.addAll(texts(yield.getValue()));
                            return null;
                        }
                    }.scan(option.getBody() != null ? List.of(option.getBody()) : option.getStatements(), null);
                }
            } else if (tree instanceof MethodInvocationTree call) {
                found.addAll(called(call));
            } else if (tree instanceof IdentifierTree name) {
                found.addAll(named(name.getName().toString()));
            }
            if (found.isEmpty()) found.add(String.valueOf(SLOT));
            return found;
        }

        private Set<String> called(MethodInvocationTree call) {
            if (!(call.getMethodSelect() instanceof MemberSelectTree select)) return Set.of();
            String name = select.getIdentifier().toString();
            List<? extends ExpressionTree> arguments = call.getArguments();
            ExpressionTree format = null;
            if (name.equals("formatted")) {
                format = select.getExpression();
            } else if (name.equals("format") && select.getExpression().toString().equals("String")) {
                boolean locale = arguments.get(0).toString().contains("Locale");
                format = arguments.get(locale ? 1 : 0);
                arguments = arguments.subList(locale ? 2 : 1, arguments.size());
            } else if (name.equals("localize") && arguments.size() == 1) {
                return texts(arguments.get(0));
            }
            if (format == null) return Set.of();
            Set<String> found = new LinkedHashSet<>();
            for (String text : texts(format)) {
                int[] next = {0};
                List<? extends ExpressionTree> values = arguments;
                found.add(FORMAT.matcher(text.replace("%%", "\uE050")).replaceAll(match -> {
                    int index = next[0]++;
                    Set<String> value = match.group().endsWith("s") && index < values.size() ? texts(values.get(index)) : Set.of();
                    String only = value.size() == 1 ? value.iterator().next() : "";
                    return only.length() == 1 && only.charAt(0) >= PARAMETER ? only : String.valueOf(SLOT);
                }).replace("%n", "\n").replace('\uE050', '%'));
            }
            return found;
        }

        private Set<String> named(String name) {
            if (method != null) {
                for (int index = 0; index < method.getParameters().size(); index++) {
                    if (method.getParameters().get(index).getName().contentEquals(name)) return Set.of(String.valueOf((char) (PARAMETER + index)));
                }
            }
            Set<String> found = new LinkedHashSet<>();
            if (locals.containsKey(name)) {
                for (ExpressionTree value : locals.get(name)) found.addAll(texts(value));
                // Declared empty and always filled in later.
                if (found.size() > 1 && found.stream().allMatch(value -> value.isEmpty() || value.length() == 1 && isSlot(value.charAt(0)))) found.remove("");
            } else if (unit.constants.containsKey(name)) {
                found.addAll(texts(unit.constants.get(name)));
            }
            return found;
        }
    }

    private static Map<String, List<ExpressionTree>> assigned(MethodTree method) {
        Map<String, List<ExpressionTree>> locals = new LinkedHashMap<>();
        new TreeScanner<Void, Void>() {
            @Override
            public Void visitVariable(VariableTree local, Void unused) {
                if ("String".equals(String.valueOf(local.getType())) || "var".equals(String.valueOf(local.getType()))) {
                    List<ExpressionTree> values = locals.computeIfAbsent(local.getName().toString(), key -> new ArrayList<>());
                    if (local.getInitializer() != null && local.getInitializer().getKind() != Tree.Kind.NULL_LITERAL) values.add(local.getInitializer());
                }
                return super.visitVariable(local, unused);
            }

            @Override
            public Void visitAssignment(AssignmentTree change, Void unused) {
                if (locals.containsKey(change.getVariable().toString())) locals.get(change.getVariable().toString()).add(change.getExpression());
                return super.visitAssignment(change, unused);
            }
        }.scan(method.getBody(), null);
        return locals;
    }

    /** {@code index + 1} adds numbers; any other sum here joins texts. */
    private static boolean isNumber(BinaryTree sum) {
        return Stream.of(sum.getLeftOperand(), sum.getRightOperand()).anyMatch(side -> side.getKind() == Tree.Kind.INT_LITERAL)
                && !sum.toString().contains("\"");
    }

    private static String simpleName(Tree tree) {
        String name = tree.toString().replaceAll("<.*", "");
        return name.substring(name.lastIndexOf('.') + 1);
    }

    private static boolean isSlot(int letter) { return letter >= SLOT && letter < PARAMETER + 64 && letter != '\uE050'; }

    /** Numbers the slots; two in a row are one, because nothing tells where the first ends. */
    private static String slots(String text) {
        StringBuilder written = new StringBuilder();
        int number = 0;
        for (int index = 0; index < text.length(); index++) {
            if (!isSlot(text.charAt(index))) written.append(text.charAt(index));
            else if (index == 0 || !isSlot(text.charAt(index - 1))) written.append('{').append(number++).append('}');
        }
        return written.toString().strip();
    }
}
