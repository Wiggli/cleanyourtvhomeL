package com.wiggli.gozofootball;

import org.junit.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

public class FormationTest {
    private List<Formation.Player> starters(String roles) {
        List<Formation.Player> players = new ArrayList<>();
        for (String role : roles.split(" ")) players.add(new Formation.Player(role, role, ""));
        return players;
    }

    @Test public void ordersLeftAndRightFromTheTeamsPerspective() {
        List<List<Formation.Player>> rows = Formation.arrange("4-3-3",
                starters("G CD-L CD-R LB RB CM LM RM F LF RF"));
        assertEquals(4, rows.size());
        assertEquals("LB", rows.get(1).get(0).role);
        assertEquals("F", rows.get(3).get(1).role);
        assertEquals("RF", rows.get(3).get(2).role);
    }

    @Test public void separatesAttackingMidfieldFromStriker() {
        List<List<Formation.Player>> rows = Formation.arrange("4-2-3-1",
                starters("G CD-L CD-R LB RB AM LM RM F AM-L AM-R"));
        assertEquals("AM-L", rows.get(3).get(0).role);
        assertEquals("F", rows.get(4).get(0).role);
    }

    @Test public void fallsBackToListWhenDataIsIncomplete() {
        List<Formation.Player> players = starters("G CD-L CD-R LB RB CM LM RM F LF RF");
        assertTrue(Formation.arrange("4-4-4", players).isEmpty());
        assertTrue(Formation.arrange("", players).isEmpty());
        assertTrue(Formation.arrange("4-3-3", players.subList(0,10)).isEmpty());
        assertTrue(Formation.arrange("4-3-3", starters("G D D D D M M M F F unknown")).isEmpty());
    }
}
