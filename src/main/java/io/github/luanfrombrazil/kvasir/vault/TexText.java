package io.github.luanfrombrazil.kvasir.vault;

/** Plain text written into a .tex file as it reads. */
final class TexText {

    private TexText() {
    }

    static String escape(String text) {
        StringBuilder tex = new StringBuilder();
        for (char c : text.replace("\r\n", "\n").replace('\r', '\n').toCharArray()) {
            switch (c) {
                case '\\' -> tex.append("\\textbackslash{}");
                case '~' -> tex.append("\\textasciitilde{}");
                case '^' -> tex.append("\\textasciicircum{}");
                case '{', '}', '$', '&', '#', '%', '_' -> tex.append('\\').append(c);
                default -> tex.append(c);
            }
        }
        return tex.toString();
    }
}
