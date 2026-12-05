package dev.johnds.isitai;

import ai.onnxruntime.*;
import android.content.res.AssetManager;
import java.io.File;
import java.nio.LongBuffer;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CancellationException;

final class Detector {
    private EttinTokenizer tokenizer;

    // Published by GPTTrace for the 1B v8s weights, applied per window.
    static final double LARGE_WINDOW_CUTOFF = 9.3;

    static final class Result {
        final double signal, logit;
        final int aboveCutoff, windows;
        Result(double signal, double logit, int aboveCutoff, int windows) {
            this.signal=signal; this.logit=logit; this.aboveCutoff=aboveCutoff; this.windows=windows;
        }
    }

    Result run(AssetManager assets, File model, String text) throws Exception {
        if (tokenizer == null) tokenizer = new EttinTokenizer(assets);
        long[][] windows = TokenWindows.split(tokenizer.encode(text));
        OrtEnvironment env = OrtEnvironment.getEnvironment();
        try (OrtSession.SessionOptions options = new OrtSession.SessionOptions()) {
            options.setIntraOpNumThreads(Math.min(4, Runtime.getRuntime().availableProcessors()));
            options.setInterOpNumThreads(1);
            options.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT);
            try (OrtSession session = env.createSession(model.getAbsolutePath(), options)) {
                double weighted = 0, weightedLogit = 0;
                int total = 0, above = 0;
                for (long[] window : windows) {
                    if (Thread.currentThread().isInterrupted()) throw new CancellationException();
                    int size = window.length - 2;
                    double logit = runWindow(env, session, window);
                    weighted += (1.0 / (1.0 + Math.exp(-logit))) * size;
                    weightedLogit += logit * size;
                    if (logit >= LARGE_WINDOW_CUTOFF) above++;
                    total += size;
                }
                if (total == 0) throw new IllegalArgumentException("No text tokens to score");
                return new Result(weighted / total, weightedLogit / total, above, windows.length);
            }
        }
    }

    private double runWindow(OrtEnvironment env, OrtSession session, long[] ids) throws Exception {
        long[] mask = new long[ids.length];
        Arrays.fill(mask, 1L);
        long[] dimensions = {1, ids.length};
        try (OnnxTensor input = OnnxTensor.createTensor(env, LongBuffer.wrap(ids), dimensions);
             OnnxTensor attention = OnnxTensor.createTensor(env, LongBuffer.wrap(mask), dimensions)) {
            Map<String,OnnxTensor> feeds = new LinkedHashMap<>();
            for (String name : session.getInputNames()) {
                if (name.equals("input_ids")) feeds.put(name, input);
                else if (name.equals("attention_mask")) feeds.put(name, attention);
                else throw new IllegalStateException("Unexpected GPTTrace input");
            }
            try (OrtSession.Result result = session.run(feeds)) {
                Object logits = result.get(0).getValue();
                if (!(logits instanceof float[][])) throw new IllegalStateException("Unexpected GPTTrace output");
                float[] scores = ((float[][]) logits)[0];
                if (scores.length != 2) throw new IllegalStateException("Unexpected GPTTrace logit count");
                double logit = (double) scores[1] - scores[0];
                if (!Double.isFinite(logit)) throw new IllegalStateException("Invalid score");
                return logit;
            }
        }
    }
}
