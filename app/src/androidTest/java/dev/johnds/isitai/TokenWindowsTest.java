package dev.johnds.isitai;

import static org.junit.Assert.*;
import android.content.Context;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public final class TokenWindowsTest {
    @Test public void longTextCoversEveryTokenOnceWithoutTinyTail() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        EttinTokenizer tokenizer = new EttinTokenizer(context.getAssets());
        StringBuilder sample = new StringBuilder();
        for (int i=0;i<320;i++) sample.append("The lamp blinked in the empty room. ");
        long[] ids=tokenizer.encode(sample.toString());
        assertTrue(ids.length>1532);
        long[][] windows=TokenWindows.split(ids);
        int offset=1, min=510, max=0;
        for (long[] w : windows) {
            assertEquals(ids[0], w[0]);
            assertEquals(ids[ids.length-1], w[w.length-1]);
            assertTrue(w.length<=512);
            for (int k=1;k<w.length-1;k++) assertEquals(ids[offset++], w[k]);
            min=Math.min(min,w.length-2);
            max=Math.max(max,w.length-2);
        }
        assertEquals(ids.length-1,offset);
        assertTrue(max-min<=1);
    }
}
