package android.speech.tts;

import android.content.Context;
import java.util.Locale;

/** Configurable silent TTS stub for lifecycle and initialization probes. */
public class TextToSpeech {

    public static final int SUCCESS = 0;
    public static final int ERROR = -1;
    public static final int LANG_AVAILABLE = 0;
    public static final int LANG_COUNTRY_AVAILABLE = 1;
    public static final int LANG_COUNTRY_VAR_AVAILABLE = 2;
    public static final int LANG_MISSING_DATA = -1;
    public static final int LANG_NOT_SUPPORTED = -2;

    public static final int QUEUE_FLUSH = 0;
    public static final int QUEUE_ADD = 1;

    public static class Engine {
        public static final String KEY_PARAM_VOLUME = "volume";
    }

    public interface OnInitListener {
        void onInit(int status);
    }

    public static int nextInitStatus = ERROR;
    public static int nextPrimaryLanguageStatus = ERROR;
    public static int nextFallbackLanguageStatus = ERROR;
    public static int nextSpeechRateStatus = ERROR;
    public static TextToSpeech lastCreated;

    private int languageCalls;

    public TextToSpeech(Context context, OnInitListener listener) {
        lastCreated = this;
        if (listener != null) {
            listener.onInit(nextInitStatus);
        }
    }

    public int setLanguage(Locale locale) {
        return languageCalls++ == 0 ? nextPrimaryLanguageStatus : nextFallbackLanguageStatus;
    }
    public int setSpeechRate(float rate) { return nextSpeechRateStatus; }
    public int setPitch(float pitch) { return SUCCESS; }
    public int speak(CharSequence text, int queueMode, android.os.Bundle params, String utteranceId) { return ERROR; }
    public int speak(String text, int queueMode, java.util.HashMap<String, String> params) { return ERROR; }
    public void stop() { }
    public void shutdown() { }
}
