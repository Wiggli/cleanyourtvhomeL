package com.wiggli.gozofootball;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

final class CompetitionMenu {
    // ESPN league crest IDs are separate from team IDs. Malta uses the league's own badge.
    enum Entry {
        CHAMPIONS("European Cups", "uefa.champions", 2),
        EUROPA("European Cups", "uefa.europa", 2310),
        CONFERENCE("European Cups", "uefa.europa.conf", 20296),
        ENGLAND("Domestic Leagues", "eng.1", 23),
        ITALY("Domestic Leagues", "ita.1", 12),
        SPAIN("Domestic Leagues", "esp.1", 15),
        GERMANY("Domestic Leagues", "ger.1", 10),
        FRANCE("Domestic Leagues", "fra.1", 9),
        PORTUGAL("Domestic Leagues", "por.1", 14),
        NETHERLANDS("Domestic Leagues", "ned.1", 11),
        MALTA("Malta", "mlt.1", 0),
        FA("Domestic Cups", "eng.fa", 40),
        LEAGUE("Domestic Cups", "eng.league_cup", 41),
        COPPA("Domestic Cups", "ita.coppa_italia", 2192),
        WORLD("International", "fifa.world", 4),
        NATIONS("International", "uefa.nations", 2395),
        EURO("International", "uefa.euro", 74),
        FRIENDLIES("International", "fifa.friendly", 53);

        final String group, slug;
        final int crest;

        Entry(String group, String slug, int crest) {
            this.group = group;
            this.slug = slug;
            this.crest = crest;
        }
    }

    static Map<String, String> sections(Set<String> catalog) {
        Map<String, String> result = new LinkedHashMap<>();
        for (Entry entry : Entry.values()) {
            if (catalog.contains(entry.slug)) result.put(entry.slug, entry.group);
        }
        for (String slug : catalog) result.putIfAbsent(slug, "Other competitions");
        return result;
    }

    static int badge(String slug) {
        for (Entry entry : Entry.values()) {
            if (entry.slug.equals(slug)) return -1 - entry.crest;
        }
        return 0;
    }
}
