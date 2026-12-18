package com.wiggli.gozofootball;

enum MatchFilter {
    ALL("All", ""), LIVE("Live", "in"), UPCOMING("Upcoming", "pre"), RESULTS("Results", "post");

    final String label;
    private final String state;

    MatchFilter(String label, String state) {
        this.label = label;
        this.state = state;
    }

    boolean includes(String phase) {
        return this == ALL || state.equals(phase);
    }
}
