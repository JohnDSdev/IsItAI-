package dev.johnds.isitai;

/** Balance context windows so the last window is not a tiny fragment. */
final class TokenWindows {
    private static final int CONTENT_LIMIT = 510;

    static long[][] split(long[] document) {
        if (document.length < 3) throw new IllegalArgumentException("No text tokens to score");
        int total = document.length - 2;
        int count = (total + CONTENT_LIMIT - 1) / CONTENT_LIMIT;
        if (count == 1) return new long[][] { document };
        long[][] result = new long[count][];
        for (int i = 0; i < count; i++) {
            int start = total * i / count, end = total * (i + 1) / count;
            long[] window = new long[end - start + 2];
            window[0] = document[0];
            System.arraycopy(document, 1 + start, window, 1, end - start);
            window[window.length - 1] = document[document.length - 1];
            result[i] = window;
        }
        return result;
    }
}
