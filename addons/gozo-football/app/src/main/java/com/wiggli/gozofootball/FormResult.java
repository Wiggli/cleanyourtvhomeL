package com.wiggli.gozofootball;

/** ESPN reports the two scores in home/away order. Show each club's own goals first. */
final class FormResult {
    private FormResult() {}

    static String score(int club, int home, int away, String left, String right) {
        if (club <= 0 || !left.matches("[0-9]+") || !right.matches("[0-9]+")) return "";
        if (club == home) return left + " – " + right;
        if (club == away) return right + " – " + left;
        return "";
    }

    static String outcome(String result) {
        switch (result) {
            case "W": return "Won";
            case "L": return "Lost";
            case "D": case "T": return "Drew";
            default: return "";
        }
    }
}
