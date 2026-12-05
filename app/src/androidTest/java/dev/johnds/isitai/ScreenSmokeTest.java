package dev.johnds.isitai;

import static org.junit.Assert.*;
import android.content.Context;
import android.content.Intent;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.uiautomator.By;
import androidx.test.uiautomator.UiDevice;
import androidx.test.uiautomator.UiObject2;
import androidx.test.uiautomator.Until;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public final class ScreenSmokeTest {
    @Test public void entersReportAndSelectsModelsWithoutRunningInference() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        UiDevice device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation());
        Intent launch = new Intent(context, MainActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        context.startActivity(launch);
        assertTrue(device.wait(Until.hasObject(By.text("Is It AI?")), 10000));
        UiObject2 editor = device.wait(Until.findObject(By.clazz("android.widget.EditText")), 5000);
        assertNotNull(editor);
        String sample="This sample checks the report screen.";
        editor.setText(sample);
        UiObject2 check=device.wait(Until.findObject(By.text("Check")),5000);
        assertNotNull(check);check.click();
        assertTrue(device.wait(Until.hasObject(By.text("Report")),5000));
        assertTrue(device.hasObject(By.text(sample)));
        UiObject2 missing = device.wait(Until.findObject(By.text("Download model")), 5000);
        assertNotNull(missing);missing.click();
        assertTrue(device.wait(Until.hasObject(By.text("Settings")),5000));
        assertNotNull(device.findObject(By.desc("Download 150M")));
        assertNotNull(device.findObject(By.desc("Download 1B")));
        device.findObject(By.desc("Use 1B")).click();
        assertTrue(device.findObject(By.desc("Use 1B")).isChecked());
        device.findObject(By.desc("Use 150M")).click();
        assertTrue(device.findObject(By.desc("Use 150M")).isChecked());
        device.findObject(By.desc("Back")).click();
        assertTrue(device.wait(Until.hasObject(By.text("Report")),5000));
        device.findObject(By.desc("Back")).click();
        assertTrue(device.wait(Until.hasObject(By.text("Is It AI?")),5000));
        assertTrue(device.hasObject(By.text(sample)));
    }
}
