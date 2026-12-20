package com.alameere.drama;

import android.app.Application;

public class App extends Application {
    @Override public void onCreate() {
        super.onCreate();
        Tls.install(this);
        Api.init(this);
        Ui.applyTheme(this);
    }
}
