package android.app;

import android.content.Context;
import android.os.Bundle;
import android.view.View;
import android.view.Window;

/** Activity exists so MainActivity compiles; nothing instantiates it headlessly. */
public class Activity extends Context {

    private final Window window = new Window();

    protected void onCreate(Bundle savedInstanceState) { }
    protected void onPause() { }
    protected void onResume() { }
    protected void onDestroy() { }
    public void onBackPressed() { }
    public void onWindowFocusChanged(boolean hasFocus) { }
    public Window getWindow() { return window; }
    public void setContentView(View view) { }
    public void setContentView(int layoutRes) { }
}
