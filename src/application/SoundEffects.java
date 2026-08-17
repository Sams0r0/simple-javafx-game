package application;

import java.net.URL;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.scene.media.AudioClip;
import javafx.scene.media.Media;
import javafx.scene.media.MediaPlayer;
import javafx.util.Duration;

public final class SoundEffects {
	public enum Sound {
		JUMP("/sounds/jump.mp3", 0.28, 0),
		CLOCK("/sounds/clock.mp3", 1.00),
		INVINCIBLE("/sounds/invincible.mp3", 1.00),
		COIN("/sounds/coin.mp3", 0.60),
		PROPELLER("/sounds/propeller.mp3", 1.00),
		MYSTERY_BOX("/sounds/mystery_box.mp3", 0.58),
		TRAIN_PASS("/sounds/train_pass.mp3", 0.58),
		TRAIN_WARNING("/sounds/train_warning.mp3", 0.74),
		ELECTRIC_GRID("/sounds/electric_grid.mp3", 0.34),
		HIT("/sounds/hit.mp3", 0.62),
		AMBIENT("/sounds/ambient.mp3", 0.30),
		BUTTON("/sounds/button.mp3", 0.48),
		PROP_PICKUP("/sounds/prop_pickup.mp3", 0.52);

		private final String resourcePath;
		private final double volume;
		private final long cooldownNanos;

		private Sound(String resourcePath, double volume) {
			this(resourcePath, volume, 0);
		}

		private Sound(String resourcePath, double volume, long cooldownMillis) {
			this.resourcePath = resourcePath;
			this.volume = volume;
			this.cooldownNanos = TimeUnit.MILLISECONDS.toNanos(cooldownMillis);
		}
	}

	private static final Set<Sound> LOOP_SOUND_TYPES = EnumSet.of(
			Sound.CLOCK,
			Sound.INVINCIBLE,
			Sound.PROPELLER,
			Sound.ELECTRIC_GRID,
			Sound.AMBIENT);
	private static final Duration LOOP_FADE_OUT_DURATION = Duration.millis(110);
	private static final Map<Sound, AudioClip> CLIPS = loadAudioClips();
	private static final Map<Sound, MediaPlayer> LOOP_PLAYERS = loadLoopPlayers();
	private static final Map<Sound, Timeline> LOOP_FADE_OUTS = new EnumMap<>(Sound.class);
	private static final Set<Sound> LOOPING_SOUNDS = EnumSet.noneOf(Sound.class);
	private static final Map<Sound, Long> LAST_PLAYED_NANOS = new EnumMap<>(Sound.class);

	private SoundEffects() {
	}

	public static void play(Sound sound) {
		if (LOOP_SOUND_TYPES.contains(sound)) {
			startLoop(sound);
			return;
		}

		long now = System.nanoTime();
		AudioClip clip = CLIPS.get(sound);
		if (clip == null || isCoolingDown(sound, now)) {
			return;
		}

		clip.setCycleCount(1);
		clip.play();
		LAST_PLAYED_NANOS.put(sound, now);
	}

	public static void startLoop(Sound sound) {
		MediaPlayer player = LOOP_PLAYERS.get(sound);
		if (player == null || LOOPING_SOUNDS.contains(sound)) {
			return;
		}

		if (stopFadeOut(sound)) {
			player.setVolume(sound.volume);
			player.play();
			LOOPING_SOUNDS.add(sound);
			return;
		}

		player.stop();
		player.seek(Duration.ZERO);
		player.setVolume(sound.volume);
		player.play();
		LOOPING_SOUNDS.add(sound);
	}

	public static void stopLoop(Sound sound) {
		MediaPlayer player = LOOP_PLAYERS.get(sound);
		if (player == null || !LOOPING_SOUNDS.remove(sound)) {
			return;
		}

		stopFadeOut(sound);
		Timeline fadeOut = new Timeline(
				new KeyFrame(
						LOOP_FADE_OUT_DURATION,
						new KeyValue(player.volumeProperty(), 0)));
		fadeOut.setOnFinished(event -> {
			player.stop();
			player.setVolume(sound.volume);
			LOOP_FADE_OUTS.remove(sound);
		});
		LOOP_FADE_OUTS.put(sound, fadeOut);
		fadeOut.play();
	}

	public static void startAmbientLoop() {
		startLoop(Sound.AMBIENT);
	}

	public static void stopAmbientLoop() {
		stopLoop(Sound.AMBIENT);
	}

	public static void stopGameEffectLoops() {
		stopLoop(Sound.CLOCK);
		stopLoop(Sound.INVINCIBLE);
		stopLoop(Sound.PROPELLER);
		stopLoop(Sound.ELECTRIC_GRID);
	}

	private static Map<Sound, AudioClip> loadAudioClips() {
		Map<Sound, AudioClip> clips = new EnumMap<>(Sound.class);
		for (Sound sound : Sound.values()) {
			if (LOOP_SOUND_TYPES.contains(sound)) {
				continue;
			}

			URL soundUrl = SoundEffects.class.getResource(sound.resourcePath);
			if (soundUrl == null) {
				System.out.println("Cannot find sound: " + sound.resourcePath);
				continue;
			}

			try {
				AudioClip clip = new AudioClip(soundUrl.toExternalForm());
				clip.setVolume(sound.volume);
				clips.put(sound, clip);
			} catch (RuntimeException exception) {
				System.out.println("Cannot load sound: " + sound.resourcePath);
			}
		}
		return clips;
	}

	private static Map<Sound, MediaPlayer> loadLoopPlayers() {
		Map<Sound, MediaPlayer> players = new EnumMap<>(Sound.class);
		for (Sound sound : LOOP_SOUND_TYPES) {
			URL soundUrl = SoundEffects.class.getResource(sound.resourcePath);
			if (soundUrl == null) {
				System.out.println("Cannot find sound: " + sound.resourcePath);
				continue;
			}

			try {
				MediaPlayer player = new MediaPlayer(new Media(soundUrl.toExternalForm()));
				player.setCycleCount(MediaPlayer.INDEFINITE);
				player.setVolume(sound.volume);
				players.put(sound, player);
			} catch (RuntimeException exception) {
				System.out.println("Cannot load looping sound: " + sound.resourcePath);
			}
		}
		return players;
	}

	private static boolean stopFadeOut(Sound sound) {
		Timeline fadeOut = LOOP_FADE_OUTS.remove(sound);
		if (fadeOut != null) {
			fadeOut.stop();
			return true;
		}
		return false;
	}

	private static boolean isCoolingDown(Sound sound, long now) {
		if (sound.cooldownNanos <= 0) {
			return false;
		}

		Long lastPlayedNanos = LAST_PLAYED_NANOS.get(sound);
		return lastPlayedNanos != null && now - lastPlayedNanos < sound.cooldownNanos;
	}
}
