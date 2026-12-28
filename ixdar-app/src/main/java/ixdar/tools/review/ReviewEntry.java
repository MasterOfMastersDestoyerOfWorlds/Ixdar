package ixdar.tools.review;

import java.time.Instant;

final class ReviewEntry {
    public String time;
    public String text;

    ReviewEntry(String text) {
        this(Instant.now().toString(), text);
    }

    ReviewEntry(String time, String text) {
        this.time = time;
        this.text = text;
    }
}
