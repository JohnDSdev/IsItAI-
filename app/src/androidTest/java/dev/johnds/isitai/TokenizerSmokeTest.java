package dev.johnds.isitai;

import static org.junit.Assert.assertArrayEquals;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public final class TokenizerSmokeTest {
    @Test public void loadsBundledTokenizerAndHandlesUnicode() throws Exception {
        EttinTokenizer t = new EttinTokenizer(
            InstrumentationRegistry.getInstrumentation().getTargetContext().getAssets());
        assertArrayEquals(new long[]{50281,12092,1533,2,50282}, t.encode("Hello world!"));
        assertArrayEquals(t.encode("typical"),t.encode("typicаl"));
        assertArrayEquals(new long[]{50281,1466,434,1611,1051,36241,22692,99,233,50282},
            t.encode("Let's try... café 🤖"));
    }
}
