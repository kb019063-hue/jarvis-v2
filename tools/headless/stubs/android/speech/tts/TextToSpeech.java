package android.speech.tts;

import android.content.Context;
import java.util.Locale;

/** Never speaks: the game falls back to silent when TTS is unavailable. */
public class TextToSpeech {

    public static final int SUCCESS = 0;
    public static final int ERROR = -1;

    public static final int QUEUE_FLUSH = 0;
    public static final int QUEUE_ADD = 1;

    public interface OnInitListener {
        void onInit(int status);
    }

    public TextToSpeech(Context context, OnInitListener listener) {
        if (listener != null) {
            listener.onInit(ERROR);
        }
    }

    public int setLanguage(Locale locale) { return ERROR; }
    public int setSpeechRate(float rate) { return ERROR; }
    public int speak(String text, int queueMode, Object params, String utteranceId) { return ERROR; }
    public void stop() { }
    public void shutdown() { }
}
