package application;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

final class RoadTrafficState {
	static final double CAR_WIDTH = Duck.GRID_SIZE * 1.95;
	static final double CAR_HEIGHT = Duck.GRID_SIZE * 1.62;

	private static final double MIN_CAR_SPEED = Duck.GRID_SIZE * 1.35;
	private static final double MAX_CAR_SPEED = Duck.GRID_SIZE * 2.85;
	private static final double MIN_CAR_SPAWN_DELAY_SECONDS = 1.05;
	private static final double MAX_CAR_SPAWN_DELAY_SECONDS = 2.75;
	private static final double CAR_SPAWN_MARGIN = Duck.GRID_SIZE;
	private static final double MIN_CAR_CLEAR_GAP = Duck.GRID_SIZE * 1.7;
	private static final double MAX_CAR_CLEAR_GAP = Duck.GRID_SIZE * 4.1;

	final TrafficDirection direction;
	final List<MovingVehicle> cars = new ArrayList<>();

	private final double speed;
	private final double laneGapMultiplier;
	private final Random random;
	private final CroppedSprite[] carSprites;
	private double nextSpawnClearGap;
	private double spawnDelaySeconds;

	RoadTrafficState(int lane, long mapSeed, double sceneWidth, CroppedSprite[] carSprites) {
		random = createLaneRandom(mapSeed, lane, 0xA24BAED4963EE407L);
		this.carSprites = carSprites;
		direction = random.nextBoolean() ? TrafficDirection.LEFT : TrafficDirection.RIGHT;
		speed = randomRange(random, MIN_CAR_SPEED, MAX_CAR_SPEED);
		laneGapMultiplier = randomRange(random, 1.0, 1.45);
		nextSpawnClearGap = randomCarClearGap();
		createInitialCars(sceneWidth);
		spawnDelaySeconds = randomRange(random, 0.35, MAX_CAR_SPAWN_DELAY_SECONDS);
	}

	void update(double deltaSeconds, double sceneWidth) {
		for (MovingVehicle car : cars) {
			car.x += direction.sign * speed * deltaSeconds;
		}
		removeOffscreenCars(sceneWidth);

		spawnDelaySeconds -= deltaSeconds;
		if (spawnDelaySeconds <= 0) {
			if (canSpawnCar(sceneWidth)) {
				spawnCar(sceneWidth);
				spawnDelaySeconds = randomRange(random, MIN_CAR_SPAWN_DELAY_SECONDS, MAX_CAR_SPAWN_DELAY_SECONDS);
			} else {
				spawnDelaySeconds = randomRange(random, 0.18, 0.42);
			}
		}
	}

	private void removeOffscreenCars(double sceneWidth) {
		Iterator<MovingVehicle> iterator = cars.iterator();
		while (iterator.hasNext()) {
			MovingVehicle car = iterator.next();
			if (isCarOffscreen(car, sceneWidth)) {
				iterator.remove();
			}
		}
	}

	private boolean isCarOffscreen(MovingVehicle car, double sceneWidth) {
		if (direction == TrafficDirection.RIGHT) {
			return car.x > sceneWidth + CAR_SPAWN_MARGIN;
		}
		return car.x + CAR_WIDTH < -CAR_SPAWN_MARGIN;
	}

	private boolean canSpawnCar(double sceneWidth) {
		double spawnX = getCarSpawnX(sceneWidth);
		for (MovingVehicle car : cars) {
			if (Math.abs(car.x - spawnX) < CAR_WIDTH + nextSpawnClearGap) {
				return false;
			}
		}
		return true;
	}

	private void spawnCar(double sceneWidth) {
		double spawnX = getCarSpawnX(sceneWidth);
		CroppedSprite carSprite = carSprites[random.nextInt(carSprites.length)];
		cars.add(new MovingVehicle(spawnX, carSprite));
		nextSpawnClearGap = randomCarClearGap();
	}

	private void createInitialCars(double sceneWidth) {
		if (sceneWidth <= 0) {
			return;
		}

		double x = randomRange(random, -CAR_WIDTH, CAR_WIDTH + randomCarClearGap());
		while (x < sceneWidth + CAR_WIDTH) {
			CroppedSprite carSprite = carSprites[random.nextInt(carSprites.length)];
			cars.add(new MovingVehicle(x, carSprite));
			x += CAR_WIDTH + randomCarClearGap();
		}
	}

	private double randomCarClearGap() {
		return randomRange(random, MIN_CAR_CLEAR_GAP, MAX_CAR_CLEAR_GAP) * laneGapMultiplier;
	}

	private double getCarSpawnX(double sceneWidth) {
		return direction == TrafficDirection.RIGHT
				? -CAR_WIDTH - CAR_SPAWN_MARGIN
				: sceneWidth + CAR_SPAWN_MARGIN;
	}

	private static Random createLaneRandom(long mapSeed, int lane, long salt) {
		long laneSeed = lane * 0x9E3779B97F4A7C15L;
		return new Random(mapSeed ^ laneSeed ^ salt);
	}

	private static double randomRange(Random random, double min, double max) {
		return min + random.nextDouble() * (max - min);
	}
}
