package com.alameere.drama;

import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;

public class ListActivity extends AppCompatActivity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Api.init(this);
        Ui.bars(this);
        String kind = getIntent().getStringExtra("kind"), arg = getIntent().getStringExtra("arg");
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setBackgroundColor(Ui.INK);
        Ui.insets(root);
        setContentView(root);
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
        TextView back = Ui.text(this, "→", 20, Ui.WHITE, true);
        back.setGravity(Gravity.CENTER);
        back.setBackground(Ui.round(Ui.SURFACE2, Ui.dp(this, 20), Ui.LINE, Ui.dp(this, 1)));
        back.setOnClickListener(v -> finish());
        bar.addView(back, new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40)));
        TextView t = Ui.text(this, getIntent().getStringExtra("title"), 18, Ui.WHITE, true);
        t.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 12), 0);
        bar.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(bar);
        GridPane pane = new GridPane(this, Data.of(kind, arg), Data.paged(kind));
        TextView refresh = Ui.text(this, "↻", 18, Ui.WHITE, true);
        refresh.setGravity(Gravity.CENTER);
        refresh.setBackground(Ui.round(Ui.SURFACE2, Ui.dp(this, 20), Ui.LINE, Ui.dp(this, 1)));
        refresh.setOnClickListener(v -> pane.reload(true));
        bar.addView(refresh, new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40)));
        root.addView(pane.view, new LinearLayout.LayoutParams(-1, 0, 1));
        pane.reload(false);
    }
}
