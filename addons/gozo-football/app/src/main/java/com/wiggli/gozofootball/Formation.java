package com.wiggli.gozofootball;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

final class Formation {
    static final class Player {
        final String role, name, number;
        Player(String role, String name, String number) {
            this.role = role;
            this.name = name;
            this.number = number;
        }

        int depth() {
            switch (role.split("-", 2)[0]) {
                case "G": case "GK": return 0;
                case "CD": case "CB": case "LB": case "RB": case "D": case "SW": return 1;
                case "LWB": case "RWB": case "WB": case "DM": case "CDM": return 2;
                case "CM": case "M": case "RM": case "LM": return 3;
                case "AM": case "CAM": case "SS": return 4;
                case "LW": case "RW": case "LF": case "RF": case "W": return 5;
                case "ST": case "CF": case "F": return 6;
                default: return -1;
            }
        }

        int lateral() {
            if (role.startsWith("L")) return -2;
            if (role.startsWith("R")) return 2;
            if (role.endsWith("-L")) return -1;
            if (role.endsWith("-R")) return 1;
            return 0;
        }
    }

    static List<List<Player>> arrange(String shape, List<Player> starters) {
        List<List<Player>> rows = new ArrayList<>();
        if (starters.size() != 11 || !shape.matches("[1-5](-[1-5]){2,4}")) return rows;
        List<Player> sorted = new ArrayList<>(starters);
        sorted.sort(Comparator.comparingInt(Player::depth));
        if (sorted.get(0).depth() != 0 || sorted.get(1).depth() == 0) return rows;
        int offset = 0;
        for (String size : ("1-" + shape).split("-")) {
            int end = offset + Integer.parseInt(size);
            if (end > sorted.size()) return new ArrayList<>();
            List<Player> line = sorted.subList(offset, end);
            line.sort(Comparator.comparingInt(Player::lateral));
            rows.add(line);
            offset = end;
        }
        return offset == sorted.size() ? rows : new ArrayList<>();
    }
}
