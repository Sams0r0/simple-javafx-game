package application;

import java.net.URL;

import javafx.animation.AnimationTimer;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;

public class Duck extends ImageView {
	public static final int GRID_SIZE = 96;
	private static final long JUMP_DURATION_NANOS = 180_000_000L;
	private static final long BLOCKED_JUMP_DURATION_NANOS = 260_000_000L;
	private static final double JUMP_ARC_HEIGHT = GRID_SIZE * 0.42;
	private static final double JUMP_SCALE_AMOUNT = 0.08;

	private final Image upImage;
	private final Image downImage;
	private final Image leftImage;
	private final Image rightImage;
	private final Image flyUpImage;
	private final Image flyDownImage;
	private final Image flySideImage;
	private final Image boxUpImage;
	private final Image boxDownImage;
	private final Image boxLeftImage;
	private final Image boxRightImage;

	private double gridWorldX;
	private double gridWorldY;
	private double visualWorldX;
	private double visualWorldY;
	private double cameraAnchorWorldY;
	private double flightVisualOffset;
	private double animationScale = 1;
	private int directionMirror = 1;
	private DuckDirection direction = DuckDirection.UP;
	private boolean flying;
	private boolean boxed;
	private boolean jumping;
	private AnimationTimer jumpAnimation;

	public Duck(double startWorldX, double startWorldY) {
		upImage = loadImage("/Image/Back.png");
		downImage = loadImage("/Image/Front.png");
		leftImage = loadImage("/Image/Left.png");
		rightImage = loadImage("/Image/Right.png");
		flyUpImage = loadImage("/Image/FlyBack.png");
		flyDownImage = loadImage("/Image/FlyFront.png");
		flySideImage = loadImage("/Image/FlyRight.png");
		boxUpImage = loadImage("/Image/BoxBack.png");
		boxDownImage = loadImage("/Image/BoxFront.png");
		boxLeftImage = loadImage("/Image/BoxLeft.png");
		boxRightImage = loadImage("/Image/BoxRight.png");

		setFitWidth(GRID_SIZE);
		setFitHeight(GRID_SIZE);
		setPreserveRatio(true);
		setMouseTransparent(true);
		updateAppearance();
		setWorldPosition(startWorldX, startWorldY);
	}

	private Image loadImage(String path) {
		URL url = getClass().getResource(path);
		if (url == null) {
			throw new IllegalArgumentException("Cannot find image: " + path);
		}
		return new Image(url.toExternalForm());
	}

	public void setWorldPosition(double worldX, double worldY) {
		if (jumpAnimation != null) {
			jumpAnimation.stop();
		}
		gridWorldX = worldX;
		gridWorldY = worldY;
		visualWorldX = worldX;
		visualWorldY = worldY;
		cameraAnchorWorldY = worldY;
		flightVisualOffset = 0;
		animationScale = 1;
		flying = false;
		boxed = false;
		direction = DuckDirection.UP;
		updateAppearance();
		jumping = false;
		applyScale();
		setScaleY(1);
	}

	public void updateScreenPosition(double cameraY) {
		setX(visualWorldX);
		setY(visualWorldY - cameraY - flightVisualOffset);
	}

	public void setFlightVisualOffset(double flightVisualOffset) {
		this.flightVisualOffset = Math.max(0, flightVisualOffset);
	}

	public void setFlying(boolean flying) {
		if (this.flying == flying) {
			return;
		}
		this.flying = flying;
		updateAppearance();
	}

	public void setBoxed(boolean boxed) {
		if (this.boxed == boxed) {
			return;
		}
		this.boxed = boxed;
		updateAppearance();
	}

	public double getCameraAnchorWorldY() {
		return cameraAnchorWorldY;
	}

	public double getGridWorldX() {
		return gridWorldX;
	}

	public double getGridWorldY() {
		return gridWorldY;
	}

	public boolean isJumping() {
		return jumping;
	}

	public boolean moveUp(Runnable onAnimationFrame) {
		return startJump(gridWorldX, gridWorldY - GRID_SIZE, DuckDirection.UP, onAnimationFrame);
	}

	public boolean moveDown(Runnable onAnimationFrame) {
		return startJump(gridWorldX, gridWorldY + GRID_SIZE, DuckDirection.DOWN, onAnimationFrame);
	}

	public boolean moveLeft(Runnable onAnimationFrame) {
		if (gridWorldX - GRID_SIZE < 0) {
			return false;
		}
		return startJump(gridWorldX - GRID_SIZE, gridWorldY, DuckDirection.LEFT, onAnimationFrame);
	}

	public boolean moveRight(double sceneWidth, Runnable onAnimationFrame) {
		if (gridWorldX + GRID_SIZE * 2 > sceneWidth) {
			return false;
		}
		return startJump(gridWorldX + GRID_SIZE, gridWorldY, DuckDirection.RIGHT, onAnimationFrame);
	}

	public boolean bumpUp(Runnable onAnimationFrame) {
		return startBlockedJump(gridWorldX, gridWorldY - GRID_SIZE, DuckDirection.UP, onAnimationFrame);
	}

	public boolean bumpDown(Runnable onAnimationFrame) {
		return startBlockedJump(gridWorldX, gridWorldY + GRID_SIZE, DuckDirection.DOWN, onAnimationFrame);
	}

	public boolean bumpLeft(Runnable onAnimationFrame) {
		return startBlockedJump(gridWorldX - GRID_SIZE, gridWorldY, DuckDirection.LEFT, onAnimationFrame);
	}

	public boolean bumpRight(Runnable onAnimationFrame) {
		return startBlockedJump(gridWorldX + GRID_SIZE, gridWorldY, DuckDirection.RIGHT, onAnimationFrame);
	}

	private boolean startJump(double targetWorldX, double targetWorldY, DuckDirection direction, Runnable onAnimationFrame) {
		if (jumping) {
			return false;
		}

		this.direction = direction;
		updateAppearance();

		double startWorldX = gridWorldX;
		double startWorldY = gridWorldY;
		jumping = true;

		jumpAnimation = new AnimationTimer() {
			private long startTime;

			@Override
			public void handle(long now) {
				if (startTime == 0) {
					startTime = now;
				}

				double progress = Math.min(1.0, (now - startTime) / (double) JUMP_DURATION_NANOS);
				double easedProgress = smoothStep(progress);
				double arcOffset = -Math.sin(Math.PI * progress) * JUMP_ARC_HEIGHT;
				double jumpScale = 1 + Math.sin(Math.PI * progress) * JUMP_SCALE_AMOUNT;

				visualWorldX = interpolate(startWorldX, targetWorldX, easedProgress);
				cameraAnchorWorldY = interpolate(startWorldY, targetWorldY, easedProgress);
				visualWorldY = cameraAnchorWorldY + arcOffset;
				animationScale = jumpScale;
				applyScale();
				setScaleY(jumpScale);

				if (progress >= 1.0) {
					stop();
					gridWorldX = targetWorldX;
					gridWorldY = targetWorldY;
					visualWorldX = targetWorldX;
					visualWorldY = targetWorldY;
					cameraAnchorWorldY = targetWorldY;
					animationScale = 1;
					applyScale();
					setScaleY(1);
					jumping = false;
				}

				onAnimationFrame.run();
			}
		};
		jumpAnimation.start();
		onAnimationFrame.run();
		return true;
	}

	private boolean startBlockedJump(double blockedWorldX, double blockedWorldY, DuckDirection direction, Runnable onAnimationFrame) {
		if (jumping) {
			return false;
		}

		this.direction = direction;
		updateAppearance();

		double startWorldX = gridWorldX;
		double startWorldY = gridWorldY;
		jumping = true;

		jumpAnimation = new AnimationTimer() {
			private long startTime;

			@Override
			public void handle(long now) {
				if (startTime == 0) {
					startTime = now;
				}

				double progress = Math.min(1.0, (now - startTime) / (double) BLOCKED_JUMP_DURATION_NANOS);
				double outAndBackProgress = progress < 0.5
						? smoothStep(progress * 2)
						: 1 - smoothStep((progress - 0.5) * 2);
				double arcOffset = -Math.sin(Math.PI * progress) * JUMP_ARC_HEIGHT * 0.75;
				double jumpScale = 1 + Math.sin(Math.PI * progress) * JUMP_SCALE_AMOUNT * 0.7;

				visualWorldX = interpolate(startWorldX, blockedWorldX, outAndBackProgress);
				cameraAnchorWorldY = interpolate(startWorldY, blockedWorldY, outAndBackProgress);
				visualWorldY = cameraAnchorWorldY + arcOffset;
				animationScale = jumpScale;
				applyScale();
				setScaleY(jumpScale);

				if (progress >= 1.0) {
					stop();
					visualWorldX = startWorldX;
					visualWorldY = startWorldY;
					cameraAnchorWorldY = startWorldY;
					animationScale = 1;
					applyScale();
					setScaleY(1);
					jumping = false;
				}

				onAnimationFrame.run();
			}
		};
		jumpAnimation.start();
		onAnimationFrame.run();
		return true;
	}

	private double interpolate(double start, double end, double progress) {
		return start + (end - start) * progress;
	}

	private double smoothStep(double progress) {
		return progress * progress * (3 - 2 * progress);
	}

	private void updateAppearance() {
		directionMirror = 1;
		if (flying) {
			switch (direction) {
			case UP:
				setImage(flyUpImage);
				break;
			case DOWN:
				setImage(flyDownImage);
				break;
			case LEFT:
				setImage(flySideImage);
				directionMirror = -1;
				break;
			case RIGHT:
				setImage(flySideImage);
				break;
			}
		} else if (boxed) {
			switch (direction) {
			case UP:
				setImage(boxUpImage);
				break;
			case DOWN:
				setImage(boxDownImage);
				break;
			case LEFT:
				setImage(boxLeftImage);
				break;
			case RIGHT:
				setImage(boxRightImage);
				break;
			}
		} else {
			switch (direction) {
			case UP:
				setImage(upImage);
				break;
			case DOWN:
				setImage(downImage);
				break;
			case LEFT:
				setImage(leftImage);
				break;
			case RIGHT:
				setImage(rightImage);
				break;
			}
		}
		applyScale();
	}

	private void applyScale() {
		setScaleX(directionMirror * animationScale);
	}

	private enum DuckDirection {
		UP,
		DOWN,
		LEFT,
		RIGHT
	}
}
