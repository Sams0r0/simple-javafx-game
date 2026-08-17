package application;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

final class TrackTrafficState {
	static final int TRAIN_LENGTH_COLUMNS = 12;
	static final double TRAIN_WIDTH = Duck.GRID_SIZE * TRAIN_LENGTH_COLUMNS;
	static final double TRAIN_HEIGHT = Duck.GRID_SIZE * 2.12;
	static final double TRAIN_SOURCE_TOP_RATIO = 0.30;
	static final double TRAIN_SOURCE_HEIGHT_RATIO = 0.42;

	private static final double MIN_TRAIN_DELAY_SECONDS = 2.4;
	private static final double MAX_TRAIN_DELAY_SECONDS = 5.2;
	private static final double TRAIN_WARNING_SECONDS = 2.0;
	private static final double TRAIN_CROSSING_SECONDS = 1.0;
	private static final double TRAIN_SPAWN_MARGIN = Duck.GRID_SIZE;

	private final int lane;
	private final Random random;
	private final TrafficDirection direction;
	final List<MovingTrain> trains = new ArrayList<>();
	private double trainDelaySeconds;
	private boolean warningPlayed;

	TrackTrafficState(int lane, long mapSeed) {
		this.lane = lane;
		random = createLaneRandom(mapSeed, lane, 0xC6BC279692B5C323L);
		direction = random.nextBoolean() ? TrafficDirection.LEFT : TrafficDirection.RIGHT;
		trainDelaySeconds = randomTrainDelay();
	}

	void update(double deltaSeconds, double sceneWidth, double cameraY, double sceneHeight) {
		for (MovingTrain train : trains) {
			train.x += train.direction.sign * train.speed * deltaSeconds;
		}
		removeOffscreenTrains(sceneWidth);
		playTrainEntrySounds(sceneWidth, cameraY, sceneHeight);

		trainDelaySeconds -= deltaSeconds;
		if (trains.isEmpty() && !warningPlayed && isTrackLaneVisible(cameraY, sceneHeight) && trainDelaySeconds <= getTrainWarningThresholdSeconds(sceneWidth)) {
			SoundEffects.play(SoundEffects.Sound.TRAIN_WARNING);
			warningPlayed = true;
		}

		if (trainDelaySeconds <= 0) {
			if (trains.isEmpty()) {
				spawnTrain(sceneWidth);
				trainDelaySeconds = randomTrainDelay();
				warningPlayed = false;
			} else {
				trainDelaySeconds = randomRange(random, 0.12, 0.28);
			}
		}
	}

	private void removeOffscreenTrains(double sceneWidth) {
		Iterator<MovingTrain> iterator = trains.iterator();
		while (iterator.hasNext()) {
			MovingTrain train = iterator.next();
			if (isTrainOffscreen(train, sceneWidth)) {
				iterator.remove();
			}
		}
	}

	private void playTrainEntrySounds(double sceneWidth, double cameraY, double sceneHeight) {
		if (!isTrackLaneVisible(cameraY, sceneHeight)) {
			return;
		}

		for (MovingTrain train : trains) {
			if (!train.entrySoundPlayed && isTrainVisibleInScene(train, sceneWidth)) {
				SoundEffects.play(SoundEffects.Sound.TRAIN_PASS);
				train.entrySoundPlayed = true;
			}
		}
	}

	private boolean isTrackLaneVisible(double cameraY, double sceneHeight) {
		double laneY = lane * Duck.GRID_SIZE - cameraY;
		return laneY + Duck.GRID_SIZE > 0 && laneY < sceneHeight;
	}

	private double getTrainWarningThresholdSeconds(double sceneWidth) {
		double speed = getTrainSpeed(sceneWidth);
		double secondsUntilEntryAfterSpawn = TRAIN_SPAWN_MARGIN / speed;
		return Math.max(0, TRAIN_WARNING_SECONDS - secondsUntilEntryAfterSpawn);
	}

	private double randomTrainDelay() {
		return randomRange(random, MIN_TRAIN_DELAY_SECONDS, MAX_TRAIN_DELAY_SECONDS);
	}

	private boolean isTrainVisibleInScene(MovingTrain train, double sceneWidth) {
		return train.x < sceneWidth && train.x + TRAIN_WIDTH > 0;
	}

	private boolean isTrainOffscreen(MovingTrain train, double sceneWidth) {
		if (train.direction == TrafficDirection.RIGHT) {
			return train.x > sceneWidth + TRAIN_SPAWN_MARGIN;
		}
		return train.x + TRAIN_WIDTH < -TRAIN_SPAWN_MARGIN;
	}

	private void spawnTrain(double sceneWidth) {
		double speed = getTrainSpeed(sceneWidth);
		double spawnX = direction == TrafficDirection.RIGHT
				? -TRAIN_WIDTH - TRAIN_SPAWN_MARGIN
				: sceneWidth + TRAIN_SPAWN_MARGIN;
		trains.add(new MovingTrain(spawnX, direction, speed));
	}

	private double getTrainSpeed(double sceneWidth) {
		double distance = sceneWidth + TRAIN_WIDTH + TRAIN_SPAWN_MARGIN * 2;
		return distance / TRAIN_CROSSING_SECONDS;
	}

	private static Random createLaneRandom(long mapSeed, int lane, long salt) {
		long laneSeed = lane * 0x9E3779B97F4A7C15L;
		return new Random(mapSeed ^ laneSeed ^ salt);
	}

	private static double randomRange(Random random, double min, double max) {
		return min + random.nextDouble() * (max - min);
	}
}
