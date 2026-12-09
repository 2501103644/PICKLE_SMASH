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

public final class ButtonSound implements AutoCloseable {
    private static final Logger LOGGER = Logger.getLogger(ButtonSound.class.getName());

    private boolean closed;
    private boolean pendingPlay;
    private boolean volumeControlWarningLogged;
    private Clip clip;
    private int volume = 100;

    public ButtonSound(String assetPath) {
        Thread loader = new Thread(() -> load(assetPath), "button-sound");
        loader.setDaemon(true);
        loader.start();
    }

    private void load(String assetPath) {
        File soundFile = AssetLoader.resolveAssetFile(assetPath);
        if (soundFile == null) {
            LOGGER.severe("Button sound asset not found: " + assetPath);
            return;
        }

        try (AudioInputStream stream = AudioSystem.getAudioInputStream(soundFile)) {
            Clip loadedClip = AudioSystem.getClip();
            loadedClip.open(stream);
            synchronized (this) {
                if (closed) {
                    loadedClip.close();
                    return;
                }
                clip = loadedClip;
                applyVolume();
                if (pendingPlay) {
                    startPlayback();
                    pendingPlay = false;
                }
            }
        } catch (UnsupportedAudioFileException | IOException | LineUnavailableException ex) {
            LOGGER.log(Level.SEVERE, "Unable to load button sound: " + soundFile.getAbsolutePath(), ex);
        }
    }

    public synchronized void play() {
        if (closed) {
            return;
        }
        if (clip == null) {
            pendingPlay = true;
            return;
        }
        startPlayback();
    }

    private void startPlayback() {
        clip.stop();
        clip.setFramePosition(0);
        clip.start();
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
            LOGGER.warning("Audio output does not support button sound volume control.");
        }
    }

    @Override
    public synchronized void close() {
        closed = true;
        pendingPlay = false;
        if (clip != null) {
            clip.stop();
            clip.close();
            clip = null;
        }
    }
}
