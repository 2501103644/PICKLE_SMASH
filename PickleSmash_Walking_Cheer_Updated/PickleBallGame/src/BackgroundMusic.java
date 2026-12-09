import java.io.File;
import java.io.IOException;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.FloatControl;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.UnsupportedAudioFileException;

public final class BackgroundMusic implements AutoCloseable {
    private static final Logger LOGGER = Logger.getLogger(BackgroundMusic.class.getName());

    private boolean closed;
    private boolean playing;
    private boolean volumeControlWarningLogged;
    private Clip clip;
    private int volume = 100;

    public BackgroundMusic(String assetPath) {
        this(assetPath, true);
    }

    public BackgroundMusic(String assetPath, boolean startImmediately) {
        playing = startImmediately;
        Thread loader = new Thread(() -> startLoop(assetPath), "background-music");
        loader.setDaemon(true);
        loader.start();
    }

    private void startLoop(String assetPath) {
        File musicFile = AssetLoader.resolveAssetFile(assetPath);
        if (musicFile == null) {
            LOGGER.severe("Background music asset not found: " + assetPath);
            return;
        }

        try (AudioInputStream stream = AudioSystem.getAudioInputStream(musicFile)) {
            Clip loadedClip = AudioSystem.getClip();
            loadedClip.open(stream);
            synchronized (this) {
                if (closed) {
                    loadedClip.close();
                    return;
                }
                clip = loadedClip;
                applyVolume();
                if (playing) {
                    loadedClip.loop(Clip.LOOP_CONTINUOUSLY);
                }
            }
        } catch (UnsupportedAudioFileException | IOException | LineUnavailableException ex) {
            LOGGER.log(Level.SEVERE, "Unable to play background music: " + musicFile.getAbsolutePath(), ex);
        }
    }

    public synchronized void playFromBeginning() {
        if (closed) {
            return;
        }
        playing = true;
        if (clip != null) {
            clip.stop();
            clip.setFramePosition(0);
            clip.loop(Clip.LOOP_CONTINUOUSLY);
        }
    }

    public synchronized void pause() {
        playing = false;
        if (clip != null) {
            clip.stop();
        }
    }

    public synchronized void resume() {
        if (closed) {
            return;
        }
        playing = true;
        if (clip != null && !clip.isRunning()) {
            if (clip.getFramePosition() >= clip.getFrameLength()) {
                clip.setFramePosition(0);
            }
            clip.loop(Clip.LOOP_CONTINUOUSLY);
        }
    }

    public synchronized void setVolume(int volume) {
        this.volume = Math.max(0, Math.min(100, volume));
        applyVolume();
    }

    private void applyVolume() {
        if (clip == null) {
            return;
        }
        if (clip.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
            FloatControl gain = (FloatControl) clip.getControl(FloatControl.Type.MASTER_GAIN);
            float decibels = volume == 0 ? gain.getMinimum() : (float) (20.0 * Math.log10(volume / 100.0));
            gain.setValue(Math.max(gain.getMinimum(), Math.min(gain.getMaximum(), decibels)));
        } else if (clip.isControlSupported(FloatControl.Type.VOLUME)) {
            FloatControl gain = (FloatControl) clip.getControl(FloatControl.Type.VOLUME);
            float level = gain.getMinimum() + (gain.getMaximum() - gain.getMinimum()) * volume / 100.0f;
            gain.setValue(level);
        } else if (!volumeControlWarningLogged) {
            volumeControlWarningLogged = true;
            LOGGER.warning("Audio output does not support background music volume control.");
        }
    }

    @Override
    public synchronized void close() {
        closed = true;
        if (clip != null) {
            clip.stop();
            clip.close();
            clip = null;
        }
    }
}
