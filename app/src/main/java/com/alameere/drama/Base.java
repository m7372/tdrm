package com.alameere.drama;

import android.os.Bundle;
import androidx.appcompat.app.AppCompatActivity;

/** Shared setup: theme colours, TV-mode orientation, remote/mouse focus ring; rebuilds after a theme or mode change. */
public class Base extends AppCompatActivity {
    private int gen;
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.screen(this);
        gen = Ui.gen;
    }
    @Override protected void onResume() {
        super.onResume();
        if (gen != Ui.gen) recreate();
    }
}
