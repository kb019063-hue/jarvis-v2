package android.widget;

import android.content.Context;
import android.view.View;

public class FrameLayout extends View {

    public FrameLayout(Context context) {
        super(context);
    }

    public void addView(View child, LayoutParams params) { }

    public static class LayoutParams {
        public static final int MATCH_PARENT = -1;
        public static final int WRAP_CONTENT = -2;

        public LayoutParams(int width, int height) { }
    }
}
