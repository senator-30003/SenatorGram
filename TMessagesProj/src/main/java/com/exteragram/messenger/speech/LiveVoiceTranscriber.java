package com.exteragram.messenger.speech;

import android.os.SystemClock;
import android.text.TextUtils;

import com.exteragram.messenger.ExteraConfig;

import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.vosk.LibVosk;
import org.vosk.LogLevel;
import org.vosk.Model;
import org.vosk.Recognizer;

import java.io.File;
import java.lang.ref.WeakReference;
import java.nio.ByteBuffer;
import java.util.concurrent.LinkedBlockingQueue;

/**
 * senatorGram: расшифровка голосового прямо во время записи.
 *
 * <p>Звук берётся из того же потока, который пишется в голосовое сообщение
 * (48 кГц, моно, 16 бит), приводится к 16 кГц и распознаётся локально моделью
 * Vosk: ничего не уходит на серверы.</p>
 *
 * <p>Модель та же, что у обычной расшифровки (папка «Vosk Models»), поэтому
 * качать что-то отдельно не нужно. После простоя модель выгружается, чтобы не
 * держать память.</p>
 */
public class LiveVoiceTranscriber {

    public interface Listener {
        void onLiveText(String text);
    }

    private static final int RECOGNITION_RATE = 16000;
    private static final int QUEUE_CHUNKS = 600; // ~11 с звука: больше не копим
    private static final long IDLE_UNLOAD_MS = 5 * 60 * 1000L;
    private static final byte[] STOP_MARKER = new byte[0];

    private static volatile LiveVoiceTranscriber instance;

    public static LiveVoiceTranscriber getInstance() {
        LiveVoiceTranscriber local = instance;
        if (local == null) {
            synchronized (LiveVoiceTranscriber.class) {
                local = instance;
                if (local == null) {
                    local = new LiveVoiceTranscriber();
                    instance = local;
                }
            }
        }
        return local;
    }

    private final Object lock = new Object();
    private final StringBuilder finalText = new StringBuilder();
    private final Runnable unloadTask = this::unloadModelIfIdle;

    private WeakReference<Listener> listener = new WeakReference<>(null);

    private volatile LinkedBlockingQueue<byte[]> queue;
    private volatile String displayText = "";
    private volatile boolean finished = true;

    private int sessionId;
    private String partialText = "";
    private Thread worker;

    private Model model;
    private String modelLanguage;

    private LiveVoiceTranscriber() {
    }

    public void setListener(Listener newListener) {
        listener = new WeakReference<>(newListener);
        if (newListener == null) {
            return;
        }
        String text = displayText;
        if (!TextUtils.isEmpty(text)) {
            newListener.onLiveText(text);
        }
    }

    public boolean isEnabled() {
        return ExteraConfig.getLiveTranscribeVoice() && VoiceRecognitionController.isCustomRecognitionEnabled();
    }

    /** Вызывается при старте записи голосового. */
    public void startSession() {
        if (!isEnabled()) {
            reset();
            return;
        }
        LinkedBlockingQueue<byte[]> sessionQueue = new LinkedBlockingQueue<>(QUEUE_CHUNKS);
        synchronized (lock) {
            queue = sessionQueue;
            finalText.setLength(0);
            partialText = "";
            displayText = "";
            finished = false;
            worker = null;
            sessionId++;
            // поток распознавания стартует сразу: модель грузится, пока человек говорит
            startWorkerLocked(sessionQueue);
        }
        AndroidUtilities.cancelRunOnUIThread(unloadTask);
        notifyListener("");
    }

    /** Сырой PCM из микрофона: 48 кГц, моно, 16 бит. */
    public void onPcmChunk(ByteBuffer chunk, int length) {
        LinkedBlockingQueue<byte[]> sessionQueue = queue;
        if (sessionQueue == null || chunk == null || length <= 0 || finished) {
            return;
        }
        if (!isEnabled()) {
            return;
        }
        byte[] copy = new byte[length];
        try {
            chunk.duplicate().get(copy, 0, length);
        } catch (Throwable error) {
            return;
        }
        synchronized (lock) {
            if (finished || queue != sessionQueue) {
                return;
            }
            if (worker == null) {
                startWorkerLocked(sessionQueue);
            }
        }
        if (sessionQueue.remainingCapacity() == 0) {
            sessionQueue.poll();
        }
        sessionQueue.offer(copy);
    }

    /** Запись остановлена: дожидаемся последних слов. */
    public void captureStopped() {
        LinkedBlockingQueue<byte[]> sessionQueue = queue;
        synchronized (lock) {
            if (worker == null || finished) {
                finished = true;
                lock.notifyAll();
                return;
            }
        }
        if (sessionQueue != null) {
            if (sessionQueue.remainingCapacity() == 0) {
                sessionQueue.poll();
            }
            sessionQueue.offer(STOP_MARKER);
        }
    }

    /**
     * Текст для отправки. Ждём не дольше {@code waitMs}; если распознавание ещё
     * не закончилось, отдаём то, что уже распознано — ровно то, что человек
     * видел на экране во время записи.
     */
    public String takeFinalText(long waitMs) {
        Thread running;
        synchronized (lock) {
            running = worker;
            if (finished || running == null) {
                return currentTextLocked();
            }
        }
        try {
            running.join(Math.max(0L, waitMs));
        } catch (Throwable ignore) {
        }
        synchronized (lock) {
            return currentTextLocked();
        }
    }

    /** Панель записи закрыта: забываем текст сессии. */
    public void reset() {
        synchronized (lock) {
            queue = null;
            finalText.setLength(0);
            partialText = "";
            displayText = "";
            finished = true;
            worker = null;
            sessionId++;
            lock.notifyAll();
        }
        notifyListener("");
    }

    // ------------------------------------------------------------------ работа

    private void startWorkerLocked(LinkedBlockingQueue<byte[]> sessionQueue) {
        String language = ExteraConfig.getRecognitionLanguage();
        if (TextUtils.isEmpty(language) || "none".equals(language)) {
            finished = true;
            return;
        }
        Thread thread = new Thread(
                () -> runRecognition(sessionQueue, sessionId, language),
                "senatorGramLiveTranscriber");
        thread.setPriority(Thread.NORM_PRIORITY - 1);
        worker = thread;
        thread.start();
    }

    private static File modelsRoot() {
        return new File(ApplicationLoader.applicationContext.getExternalFilesDir(null), "Vosk Models");
    }

    private void runRecognition(LinkedBlockingQueue<byte[]> sessionQueue, int mySession, String language) {
        Recognizer recognizer = null;
        try {
            Model localModel = obtainModel(language);
            if (localModel == null) {
                return;
            }
            recognizer = new Recognizer(localModel, RECOGNITION_RATE);
            while (true) {
                byte[] chunk = sessionQueue.take();
                if (chunk.length == 0) {
                    break;
                }
                byte[] pcm = downSample(chunk);
                if (pcm.length == 0) {
                    continue;
                }
                if (recognizer.acceptWaveForm(pcm, pcm.length)) {
                    String text = extractText(recognizer.getResult());
                    String shown;
                    synchronized (lock) {
                        if (mySession != sessionId) {
                            return;
                        }
                        appendLocked(text);
                        partialText = "";
                        shown = currentTextLocked();
                        displayText = shown;
                    }
                    notifyListener(shown);
                } else {
                    String partial = extractText(recognizer.getPartialResult());
                    String shown;
                    boolean changed;
                    synchronized (lock) {
                        if (mySession != sessionId) {
                            return;
                        }
                        changed = !partial.equals(partialText);
                        partialText = partial;
                        shown = currentTextLocked();
                        displayText = shown;
                    }
                    if (changed) {
                        notifyListener(shown);
                    }
                }
            }
            String rest = extractText(recognizer.getFinalResult());
            String shown;
            synchronized (lock) {
                if (mySession != sessionId) {
                    return;
                }
                appendLocked(rest);
                partialText = "";
                shown = currentTextLocked();
                displayText = shown;
            }
            notifyListener(shown);
        } catch (Throwable error) {
            FileLog.e("LiveVoiceTranscriber: ошибка распознавания", error);
        } finally {
            if (recognizer != null) {
                try {
                    recognizer.close();
                } catch (Throwable ignore) {
                }
            }
            synchronized (lock) {
                if (mySession == sessionId) {
                    finished = true;
                    lock.notifyAll();
                }
            }
            scheduleUnload();
        }
    }

    private void appendLocked(String text) {
        if (TextUtils.isEmpty(text)) {
            return;
        }
        if (finalText.length() > 0) {
            finalText.append(' ');
        }
        finalText.append(text.trim());
    }

    private String currentTextLocked() {
        String text = finalText.toString();
        if (!TextUtils.isEmpty(partialText)) {
            text = TextUtils.isEmpty(text) ? partialText : text + " " + partialText;
        }
        return text.trim();
    }

    private void notifyListener(final String text) {
        if (listener.get() == null) {
            return;
        }
        AndroidUtilities.runOnUIThread(() -> {
            Listener target = listener.get();
            if (target != null) {
                target.onLiveText(text);
            }
        });
    }

    // ------------------------------------------------------------------ модель

    private Model obtainModel(String language) {
        synchronized (lock) {
            if (model != null && language.equals(modelLanguage)) {
                return model;
            }
            closeModelLocked();
        }
        File directory = new File(modelsRoot(), language);
        if (!directory.isDirectory()) {
            FileLog.d("LiveVoiceTranscriber: модель не скачана: " + language);
            return null;
        }
        long startedAt = SystemClock.elapsedRealtime();
        Model loaded;
        try {
            LibVosk.setLogLevel(LogLevel.WARNINGS);
            loaded = new Model(directory.getAbsolutePath());
        } catch (Throwable error) {
            FileLog.e("LiveVoiceTranscriber: не удалось загрузить модель " + language, error);
            return null;
        }
        synchronized (lock) {
            if (model != null) {
                try {
                    loaded.close();
                } catch (Throwable ignore) {
                }
                return model;
            }
            model = loaded;
            modelLanguage = language;
        }
        FileLog.d("LiveVoiceTranscriber: модель " + language + " загружена за "
                + (SystemClock.elapsedRealtime() - startedAt) + " мс");
        return loaded;
    }

    private void closeModelLocked() {
        if (model == null) {
            return;
        }
        try {
            model.close();
        } catch (Throwable ignore) {
        }
        model = null;
        modelLanguage = null;
    }

    private void scheduleUnload() {
        AndroidUtilities.cancelRunOnUIThread(unloadTask);
        AndroidUtilities.runOnUIThread(unloadTask, IDLE_UNLOAD_MS);
    }

    private void unloadModelIfIdle() {
        synchronized (lock) {
            if (!finished || model == null) {
                return;
            }
            closeModelLocked();
        }
        FileLog.d("LiveVoiceTranscriber: модель выгружена после простоя");
    }

    // ------------------------------------------------------------------- звук

    private static String extractText(String json) {
        if (TextUtils.isEmpty(json)) {
            return "";
        }
        try {
            JSONObject object = new JSONObject(json);
            String text = object.optString("text", "");
            if (TextUtils.isEmpty(text)) {
                text = object.optString("partial", "");
            }
            return text == null ? "" : text.trim();
        } catch (Throwable error) {
            return "";
        }
    }

    /** 48 кГц -> 16 кГц, усреднение по трём отсчётам. */
    private static byte[] downSample(byte[] source) {
        int samples = source.length / 2;
        int outSamples = samples / 3;
        if (outSamples <= 0) {
            return STOP_MARKER;
        }
        byte[] result = new byte[outSamples * 2];
        for (int i = 0; i < outSamples; i++) {
            int base = i * 6;
            int sum = 0;
            for (int k = 0; k < 3; k++) {
                int low = source[base + k * 2] & 0xFF;
                int high = source[base + k * 2 + 1];
                sum += (high << 8) | low;
            }
            int value = sum / 3;
            result[i * 2] = (byte) (value & 0xFF);
            result[i * 2 + 1] = (byte) ((value >> 8) & 0xFF);
        }
        return result;
    }
}
