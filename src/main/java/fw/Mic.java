package fw;

import javax.sound.sampled.*;

/** Only measures loudness. Nothing is recorded or sent. */
final class Mic {
    static volatile boolean on, failed;
    static volatile long lastVoice;
    static volatile int sensitivity = 50;

    static void start() {
        Thread t = new Thread(() -> {
            while (true) {
                try {
                    if (!on) { Thread.sleep(100); continue; }
                    AudioFormat f = new AudioFormat(16000f, 16, 1, true, false);
                    try (TargetDataLine line = AudioSystem.getTargetDataLine(f)) {
                        line.open(f);
                        line.start();
                        failed = false;
                        byte[] b = new byte[1600];
                        while (on) {
                            int n = line.read(b, 0, b.length);
                            double sum = 0;
                            for (int i = 0; i + 1 < n; i += 2) {
                                double v = (short) ((b[i] & 255) | (b[i + 1] << 8)) / 32768.0;
                                sum += v * v;
                            }
                            double limit = (101 - sensitivity) * 0.0004;
                            if (n > 0 && Math.sqrt(sum / (n / 2.0)) > limit) lastVoice = System.currentTimeMillis();
                        }
                    }
                } catch (InterruptedException e) {
                    return;
                } catch (Exception e) {
                    failed = true; // no usable mic: the Y key alone counts as talking
                    try { Thread.sleep(2000); } catch (InterruptedException x) { return; }
                }
            }
        }, "fakewords-mic");
        t.setDaemon(true);
        t.start();
    }
}
