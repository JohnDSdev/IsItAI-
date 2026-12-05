package dev.johnds.isitai;

import ai.onnxruntime.*;
import android.content.res.AssetManager;
import java.io.File;
import java.nio.LongBuffer;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

final class Detector {
    private EttinTokenizer tokenizer;

    static final class Result {
        final double score;
        final boolean truncated;
        Result(double score, boolean truncated){this.score=score;this.truncated=truncated;}
    }

    Result run(AssetManager assets, File model, String text) throws Exception {
        if (tokenizer == null) tokenizer = new EttinTokenizer(assets);
        long[] ids = tokenizer.encode(text);
        boolean truncated=ids.length>512;
        if(truncated){ids=Arrays.copyOf(ids,512);ids[511]=50282;}
        long[] mask = new long[ids.length];
        Arrays.fill(mask, 1L);
        long[] dimensions = {1, ids.length};

        OrtEnvironment env = OrtEnvironment.getEnvironment();
        try(OrtSession.SessionOptions options = new OrtSession.SessionOptions()) {
            options.setIntraOpNumThreads(Math.min(4,Runtime.getRuntime().availableProcessors()));
            options.setInterOpNumThreads(1);
            options.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT);
            try(OrtSession session = env.createSession(model.getAbsolutePath(), options);
                OnnxTensor input = OnnxTensor.createTensor(env, LongBuffer.wrap(ids), dimensions);
                OnnxTensor attention = OnnxTensor.createTensor(env, LongBuffer.wrap(mask), dimensions)){
                Map<String,OnnxTensor> feeds=new LinkedHashMap<>();
                for(String name:session.getInputNames()){
                    if(name.equals("input_ids"))feeds.put(name,input);
                    else if(name.equals("attention_mask"))feeds.put(name,attention);
                    else throw new IllegalStateException("Unexpected GPTTrace input");
                }
                try(OrtSession.Result result=session.run(feeds)){
                    Object logits = result.get(0).getValue();
                    if(!(logits instanceof float[][]))throw new IllegalStateException("Unexpected GPTTrace output");
                    float[] scores=((float[][])logits)[0];
                    if(scores.length!=2)throw new IllegalStateException("Unexpected GPTTrace logit count");
                    double ai=1.0/(1.0+Math.exp((double)scores[0]-scores[1]));
                    if(!Double.isFinite(ai))throw new IllegalStateException("Invalid score");
                    return new Result(ai,truncated);
                }
            }
        }
    }
}
