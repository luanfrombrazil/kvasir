package io.github.luanfrombrazil.kvasir.note;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The completion of the .tex, worked out on the text alone: what is being typed at the cursor, the
 * entries that fit it, and the text an entry writes. In a snippet, # marks the places the cursor goes:
 * the first one at once, the others with Tab.
 */
public final class TexCompletion {

    /** What is being completed. */
    public enum Kind { COMMAND, ENVIRONMENT, CITATION, LABEL }

    /** What is typed at the cursor: the kind, where it starts and what it says so far. */
    public record Query(Kind kind, int start, String typed) {
    }

    /** One entry of the list: the name shown, a short detail beside it and the snippet it writes. */
    public record Entry(String name, String detail, String snippet, int weight) {
    }

    /** The text an entry writes in place of [start, end), the cursor at caret and the other fields after. */
    public record Insertion(int start, int end, String text, int caret, List<Integer> fields) {
    }

    private static final int MAX = 40;
    private static final Pattern NEW_COMMAND = Pattern.compile(
            "\\\\(?:re)?newcommand\\*?\\s*\\{?\\\\([A-Za-z@]+)}?\\s*(?:\\[(\\d)])?");
    private static final Pattern DECLARE = Pattern.compile("\\\\DeclareMathOperator\\*?\\s*\\{\\\\([A-Za-z]+)}");
    private static final Pattern NEW_ENV = Pattern.compile("\\\\newenvironment\\s*\\{([A-Za-z*]+)}");
    private static final Pattern LABEL = Pattern.compile("\\\\label\\s*\\{([^}]+)}");
    private static final Pattern USE = Pattern.compile("\\\\([A-Za-z]+)");
    private static final Set<String> CITES = Set.of("cite", "citep", "citet", "parencite", "textcite", "autocite",
            "footcite", "nocite", "citeauthor", "citeyear");
    private static final Set<String> REFS = Set.of("ref", "eqref", "autoref", "cref", "Cref", "pageref", "nameref");

    /** The commands everybody uses, the most used first. */
    private static final String[] COMMANDS = {
            "section{#}", "subsection{#}", "textbf{#}", "emph{#}", "item #", "label{#}", "ref{#}", "cite{#}",
            "frac{#}{#}", "textit{#}", "subsubsection{#}", "paragraph{#}", "includegraphics[width=0.8\\linewidth]{#}",
            "caption{#}", "footnote{#}", "sqrt{#}", "sum_{#}^{#}", "int_{#}^{#}", "alpha", "beta", "gamma", "delta",
            "epsilon", "varepsilon", "theta", "lambda", "mu", "pi", "sigma", "phi", "varphi", "omega", "infty",
            "cdot", "times", "leq", "geq", "neq", "approx", "to", "rightarrow", "Rightarrow", "Leftrightarrow",
            "partial", "nabla", "mathbb{#}", "mathbf{#}", "mathrm{#}", "mathcal{#}", "text{#}", "left( # \\right)",
            "left[ # \\right]", "left\\{ # \\right\\}", "lim_{# \\to #}", "prod_{#}^{#}", "hat{#}", "bar{#}",
            "vec{#}", "dot{#}", "overline{#}", "underline{#}", "texttt{#}", "textsc{#}", "url{#}", "href{#}{#}",
            "eqref{#}", "autoref{#}", "pageref{#}", "chapter{#}", "part{#}", "subparagraph{#}", "title{#}",
            "author{#}", "date{#}", "maketitle", "tableofcontents", "newpage", "clearpage", "noindent", "centering",
            "hline", "vspace{#}", "hspace{#}", "quad", "qquad", "ldots", "cdots", "vdots", "ddots", "zeta", "eta",
            "iota", "kappa", "nu", "xi", "rho", "tau", "upsilon", "chi", "psi", "Gamma", "Delta", "Theta", "Lambda",
            "Xi", "Pi", "Sigma", "Phi", "Psi", "Omega", "vartheta", "varrho", "varsigma", "pm", "mp", "div", "ast",
            "circ", "bullet", "equiv", "sim", "simeq", "cong", "propto", "ll", "gg", "subset", "subseteq", "supset",
            "supseteq", "in", "notin", "ni", "cup", "cap", "setminus", "emptyset", "forall", "exists", "neg",
            "land", "lor", "implies", "iff", "mapsto", "leftarrow", "Leftarrow", "uparrow", "downarrow",
            "langle # \\rangle", "lfloor # \\rfloor", "lceil # \\rceil", "binom{#}{#}", "dfrac{#}{#}",
            "tfrac{#}{#}", "sqrt[#]{#}", "log", "ln", "exp", "sin", "cos", "tan", "arcsin", "arccos", "arctan",
            "sinh", "cosh", "tanh", "max", "min", "sup", "inf", "det", "dim", "ker", "deg", "gcd", "operatorname{#}",
            "iint", "iiint", "oint", "bigcup_{#}^{#}", "bigcap_{#}^{#}", "displaystyle", "tilde{#}",
            "widehat{#}", "widetilde{#}", "overrightarrow{#}", "underbrace{#}_{#}", "overbrace{#}^{#}",
            "boxed{#}", "mathit{#}", "mathsf{#}", "mathfrak{#}", "textrm{#}", "textsf{#}", "textup{#}",
            "textnormal{#}", "small", "large", "Large", "footnotesize", "tiny", "huge", "Huge", "normalsize",
            "bfseries", "itshape", "ttfamily", "item[#] #", "usepackage{#}", "input{#}", "include{#}",
            "bibliography{#}", "bibliographystyle{#}", "printbibliography", "newcommand{\\#}[#]{#}",
            "renewcommand{\\#}{#}", "DeclareMathOperator{\\#}{#}", "multicolumn{#}{#}{#}", "multirow{#}{#}{#}",
            "cline{#}", "toprule", "midrule", "bottomrule", "textwidth", "linewidth", "nonumber", "notag",
            "tag{#}", "intertext{#}", "phantom{#}", "smallskip", "medskip", "bigskip", "linebreak", "newline",
            "pagebreak", "S", "P", "dag", "ddag", "copyright", "LaTeX", "TeX", "today", "nota{#}",
    };

    /** The environments, the most used first, each with what goes inside. */
    private static final String[][] ENVIRONMENTS = {
            {"itemize", "\\item #"}, {"enumerate", "\\item #"}, {"equation", "#"}, {"align", "#"},
            {"figure", "\\centering\n\\includegraphics[width=0.8\\linewidth]{#}\n\\caption{#}\n\\label{fig:#}"},
            {"table", "\\centering\n\\begin{tabular}{#}\n\\end{tabular}\n\\caption{#}\n\\label{tab:#}"},
            {"tabular", "#"}, {"description", "\\item[#] #"}, {"equation*", "#"}, {"align*", "#"},
            {"center", "#"}, {"quote", "#"}, {"cases", "#"}, {"pmatrix", "#"}, {"bmatrix", "#"}, {"matrix", "#"},
            {"vmatrix", "#"}, {"gather", "#"}, {"gather*", "#"}, {"multline", "#"}, {"split", "#"},
            {"aligned", "#"}, {"array", "#"}, {"verbatim", "#"}, {"lstlisting", "#"}, {"minipage", "#"},
            {"abstract", "#"}, {"theorem", "#"}, {"lemma", "#"}, {"proof", "#"}, {"definition", "#"},
            {"proposition", "#"}, {"corollary", "#"}, {"remark", "#"}, {"example", "#"}, {"flushleft", "#"},
            {"flushright", "#"}, {"quotation", "#"}, {"thebibliography", "\\bibitem{#} #"},
    };

    private static final List<Entry> BUILT_IN = new ArrayList<>();
    private static final List<Entry> BUILT_IN_ENVIRONMENTS = new ArrayList<>();

    static {
        int weight = 10_000;
        for (String command : COMMANDS) {
            int name = 0;
            while (name < command.length() && (Character.isLetter(command.charAt(name)))) {
                name++;
            }
            if (name == 0) {
                name = 1;
            }
            String detail = command.substring(name).replace("#", "").strip();
            BUILT_IN.add(new Entry("\\" + command.substring(0, name), detail, "\\" + command, weight--));
        }
        weight = 5_000;
        for (String[] environment : ENVIRONMENTS) {
            String snippet = "\\begin{" + environment[0] + "}\n" + indented(environment[1]) + "\n\\end{"
                    + environment[0] + "}";
            BUILT_IN_ENVIRONMENTS.add(new Entry(environment[0], "", snippet, weight));
            BUILT_IN.add(new Entry("\\begin{" + environment[0] + "}", "", snippet, weight--));
        }
    }

    private static String indented(String body) {
        return TexEnter.LEVEL + body.replace("\n", "\n" + TexEnter.LEVEL);
    }

    private TexCompletion() {
    }

    /** What is being typed at the cursor, or null when nothing is to complete there. */
    public static Query query(String text, int caret) {
        int start = caret;
        while (start > 0 && Character.isLetter(text.charAt(start - 1))) {
            start--;
        }
        if (start < caret && start > 0 && text.charAt(start - 1) == '\\' && !TexEnter.escaped(text, start - 1)) {
            return new Query(Kind.COMMAND, start - 1, text.substring(start, caret));
        }
        int open = caret;
        while (open > 0 && "{}\\\n%$".indexOf(text.charAt(open - 1)) < 0 && caret - open < 200) {
            open--;
        }
        if (open == 0 || text.charAt(open - 1) != '{') {
            return null;
        }
        int name = open - 1;
        while (name > 0 && (Character.isLetter(text.charAt(name - 1)) || text.charAt(name - 1) == '*')) {
            name--;
        }
        if (name == 0 || text.charAt(name - 1) != '\\') {
            return null;
        }
        String command = text.substring(name, open - 1).replace("*", "");
        String inside = text.substring(open, caret);
        if (command.equals("begin") || command.equals("end")) {
            return inside.matches("[A-Za-z*]*") ? new Query(Kind.ENVIRONMENT, name - 1, inside) : null;
        }
        boolean cite = CITES.contains(command);
        if (cite || REFS.contains(command)) {
            int comma = inside.lastIndexOf(',');
            String typed = inside.substring(comma + 1).stripLeading();
            return new Query(cite ? Kind.CITATION : Kind.LABEL, caret - typed.length(), typed);
        }
        return null;
    }

    /** The commands, environments and labels the note and its preamble add, ready to merge with the built-in ones. */
    public static List<Entry> own(String preamble, String text) {
        List<Entry> found = new ArrayList<>();
        String all = (preamble == null ? "" : preamble) + "\n" + text;
        Matcher command = NEW_COMMAND.matcher(all);
        while (command.find()) {
            int arguments = command.group(2) == null ? 0 : Integer.parseInt(command.group(2));
            found.add(new Entry("\\" + command.group(1), "{}".repeat(arguments),
                    "\\" + command.group(1) + "{#}".repeat(arguments), 20_000));
        }
        Matcher operator = DECLARE.matcher(all);
        while (operator.find()) {
            found.add(new Entry("\\" + operator.group(1), "", "\\" + operator.group(1), 20_000));
        }
        Matcher environment = NEW_ENV.matcher(all);
        while (environment.find()) {
            String name = environment.group(1);
            found.add(new Entry(name, "", "\\begin{" + name + "}\n" + indented("#") + "\n\\end{" + name + "}", 20_000));
        }
        return found;
    }

    /** The labels of the note. */
    public static List<Entry> labels(String text) {
        Map<String, Entry> found = new LinkedHashMap<>();
        Matcher label = LABEL.matcher(text);
        while (label.find()) {
            String name = label.group(1).strip();
            found.putIfAbsent(name, new Entry(name, "", name, 0));
        }
        return new ArrayList<>(found.values());
    }

    /** How many times each command is used in the text: the ones used most come first. */
    public static Map<String, Integer> uses(String text) {
        Map<String, Integer> uses = new HashMap<>();
        Matcher use = USE.matcher(text);
        while (use.find()) {
            uses.merge("\\" + use.group(1), 1, Integer::sum);
        }
        return uses;
    }

    /**
     * The entries for the query: first those that start with what is typed, then those that only
     * contain it, each part the most used first.
     *
     * @param own the entries of the note: its commands, or the citation keys, or the labels
     */
    public static List<Entry> suggest(Query query, List<Entry> own, Map<String, Integer> uses) {
        List<Entry> pool = new ArrayList<>(own);
        if (query.kind() == Kind.COMMAND) {
            pool.addAll(BUILT_IN);
        } else if (query.kind() == Kind.ENVIRONMENT) {
            pool.addAll(BUILT_IN_ENVIRONMENTS);
        }
        String typed = query.typed().toLowerCase(Locale.ROOT);
        String needle = query.kind() == Kind.COMMAND ? "\\" + typed : typed;
        List<Entry> starts = new ArrayList<>();
        List<Entry> contains = new ArrayList<>();
        Set<String> seen = new java.util.HashSet<>();
        for (Entry entry : pool) {
            String name = entry.name().toLowerCase(Locale.ROOT);
            if (!seen.add(entry.name() + entry.snippet())) {
                continue;
            }
            if (name.startsWith(needle)) {
                starts.add(entry);
            } else if (!typed.isEmpty() && name.contains(typed)) {
                contains.add(entry);
            }
        }
        Comparator<Entry> order = Comparator.comparingInt((Entry e) -> -uses.getOrDefault(baseName(e), 0))
                .thenComparingInt(e -> -e.weight());
        starts.sort(order);
        contains.sort(order);
        List<Entry> result = new ArrayList<>(starts);
        result.addAll(contains);
        // A name typed whole and alone is not worth a list.
        if (result.size() == 1 && result.getFirst().name().equalsIgnoreCase(needle)
                && result.getFirst().snippet().equals(result.getFirst().name())) {
            return List.of();
        }
        return result.size() > MAX ? result.subList(0, MAX) : result;
    }

    private static String baseName(Entry entry) {
        String name = entry.name();
        int brace = name.indexOf('{');
        return brace > 0 ? name.substring(0, brace) : name;
    }

    /** The text the entry writes for the query, with the indent of the line for the lines it adds. */
    public static Insertion insert(String text, int caret, Query query, Entry entry) {
        int end = caret;
        while (end < text.length() && Character.isLetter(text.charAt(end)) && query.kind() == Kind.COMMAND) {
            end++;
        }
        String snippet;
        if (query.kind() == Kind.CITATION || query.kind() == Kind.LABEL) {
            while (end < text.length() && "},".indexOf(text.charAt(end)) < 0 && text.charAt(end) != '\n') {
                end++;
            }
            char next = end < text.length() ? text.charAt(end) : '\n';
            // Before a comma the list goes on, and its brace is further on; before its brace the cursor
            // goes past it; at the end of the line the brace is still to be written.
            snippet = entry.snippet() + (next == ',' ? "" : "}") + "#";
            if (next == '}') {
                end++;
            }
        } else if (query.kind() == Kind.ENVIRONMENT) {
            if (end < text.length() && text.charAt(end) == '}') {
                end++;
            }
            boolean closing = text.startsWith("\\end", query.start());
            snippet = closing ? "\\end{" + entry.name() + "}#" : entry.snippet();
        } else {
            snippet = entry.snippet();
        }
        if (!snippet.contains("#")) {
            snippet += "#";
        }
        int lineStart = TexEnter.lineStart(text, query.start());
        String indent = TexEnter.indentOf(text.substring(lineStart, query.start()));
        snippet = snippet.replace("\n", "\n" + indent);
        StringBuilder written = new StringBuilder();
        List<Integer> fields = new ArrayList<>();
        for (int i = 0; i < snippet.length(); i++) {
            char c = snippet.charAt(i);
            if (c == '#') {
                fields.add(query.start() + written.length());
            } else {
                written.append(c);
            }
        }
        int first = fields.removeFirst();
        return new Insertion(query.start(), end, written.toString(), first, fields);
    }
}
