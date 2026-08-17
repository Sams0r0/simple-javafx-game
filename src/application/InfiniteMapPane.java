package application;

import java.net.URL;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.IntConsumer;

import javafx.animation.AnimationTimer;
import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.beans.property.ReadOnlyIntegerWrapper;
import javafx.event.ActionEvent;
import javafx.geometry.Pos;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;

/**
 * 无限地图主游戏面板：在 Canvas 上绘制 procedurally 生成的车道、
 * 障碍与交通，处理玩家移动、碰撞、道具效果，并托管分数与 Game Over UI。
 * 由 {@link GameLauncher} 嵌入场景并控制暂停与菜单切换。
 */
public class InfiniteMapPane extends Pane {
	/** 单格边长，与 {@link Duck#GRID_SIZE} 一致 */
	private static final double TILE_SIZE = Duck.GRID_SIZE;
	/** 草地进行（非起始区）时的树木生成概率 */
	private static final double TREE_CHANCE = 0.45;
	/** 起始安全区内树木生成概率（低于 {@link #TREE_CHANCE}） */
	private static final double STARTING_TREE_CHANCE = 0.14;
	/** 施工区 2×2 电网锚点的生成概率 */
	private static final double ELECTRIC_GRID_ANCHOR_CHANCE = 0.085;
	/** 施工区土堆的生成概率 */
	private static final double DIRT_PILE_CHANCE = 0.34;
	/** 起始安全区最下方车道（玩家出生行） */
	private static final int STARTING_AREA_BOTTOM_LANE = LaneGenerator.STARTING_AREA_BOTTOM_LANE;
	/** 起始区出生列左右各保留的空格半径（lane ≥ -1 时） */
	private static final int STARTING_CLEAR_COLUMN_RADIUS = 2;
	/** 树木绘制高度（相对格子的倍数） */
	private static final double TREE_HEIGHT = TILE_SIZE * 1.16;
	/** 电网占用 2×2 格时的绘制边长 */
	private static final double ELECTRIC_GRID_SIZE = TILE_SIZE * 2;
	/** 土堆最大绘制宽度 */
	private static final double DIRT_PILE_MAX_WIDTH = TILE_SIZE * 0.96;
	/** 土堆最大绘制高度 */
	private static final double DIRT_PILE_MAX_HEIGHT = TILE_SIZE * 0.68;
	/** 玩家在屏幕上的纵向锚点比例（0=顶，1=底） */
	private static final double PLAYER_SCREEN_Y_RATIO = 0.68;
	/** 玩家碰撞盒相对格子的内缩距离 */
	private static final double PLAYER_HITBOX_INSET = TILE_SIZE * 0.22;
	/** 可放置道具格子的基础生成概率 */
	private static final double PROP_SPAWN_CHANCE = 0.07;
	/** 道具精灵的最大绘制边长 */
	private static final double PROP_MAX_SIZE = TILE_SIZE * 0.62;
	/** 短时道具效果（金币除外）持续时长（纳秒） */
	private static final long SHORT_EFFECT_NANOS = 5_000_000_000L;
	/** 纸袋反向操控效果持续时长（纳秒） */
	private static final long REVERSE_CONTROLS_NANOS = 6_000_000_000L;
	/** 时钟减速时交通速度倍率 */
	private static final double TRAFFIC_SLOW_MULTIPLIER = 0.25;
	/** 螺旋桨起飞动画时长（纳秒） */
	private static final long FLIGHT_TAKEOFF_NANOS = 550_000_000L;
	/** 螺旋桨降落动画时长（纳秒） */
	private static final long FLIGHT_LANDING_NANOS = 650_000_000L;
	/** 飞行时玩家视觉抬升高度 */
	private static final double FLIGHT_VISUAL_HEIGHT = TILE_SIZE * 0.72;
	/** 飞行悬停时的上下摆动幅度 */
	private static final double FLIGHT_HOVER_BOB = TILE_SIZE * 0.05;
	/** 触发电网环境音时，玩家周围检测半径（格数） */
	private static final int ELECTRIC_GRID_SOUND_RADIUS_CELLS = 1;

	/** 背景 Canvas，车道与障碍均绘制于此 */
	private final Canvas canvas = new Canvas();
	private final Image roadImage = loadImage("/pictures/road.png");
	private final Image grasslandImage = loadImage("/pictures/grassland.png");
	private final Image trackImage = loadImage("/pictures/track.png");
	private final Image constructionImage = loadImage("/pictures/construction.png");
	private final Image trainImage = loadImage("/pictures/train.png");
	private final CroppedSprite[] carSprites = {
			createCroppedSprite("/pictures/Car1.png"),
			createCroppedSprite("/pictures/Car2.png"),
			createCroppedSprite("/pictures/Car3.png"),
			createCroppedSprite("/pictures/Car4.png")
	};
	private final CroppedSprite[] treeSprites = {
			createCroppedSprite("/pictures/Tree1.png"),
			createCroppedSprite("/pictures/Tree2.png"),
			createCroppedSprite("/pictures/Tree3.png"),
			createCroppedSprite("/pictures/Tree4.png")
	};
	private final Map<ConstructionObstacleType, CroppedSprite> constructionObstacleSprites = createConstructionObstacleSprites();
	private final Map<PropType, CroppedSprite> propSprites = createPropSprites();
	/** 玩家角色（Duck），位于 Canvas 之上以便跳跃动画 */
	private final Duck player = new Duck(0, 0);
	private final Label scoreLabel = new Label();
	private final Label difficultyLabel = new Label();
	private final StackPane gameOverOverlay = new StackPane();
	private final Label gameOverReasonLabel = new Label();
	private final Label gameOverScoreLabel = new Label();
	private final Label gameOverHighScoreLabel = new Label();
	/** 按种子确定性生成各车道类型 */
	private final LaneGenerator laneGenerator;
	/** 各道路车道的车辆状态，按 lane 索引缓存 */
	private final Map<Integer, RoadTrafficState> roadTrafficStates = new HashMap<>();
	/** 各铁轨车道的列车状态，按 lane 索引缓存 */
	private final Map<Integer, TrackTrafficState> trackTrafficStates = new HashMap<>();
	/** 保证前方存在可通行安全路径，避免无解局面 */
	private final SafePathGenerator safePathGenerator = new SafePathGenerator();
	/** 本局已拾取道具的 (lane, column) 键集合 */
	private final Set<Long> collectedPropCells = new HashSet<>();
	/** 每帧驱动交通更新与场景重绘 */
	private final AnimationTimer trafficAnimation;
	private final ReadOnlyIntegerWrapper score = new ReadOnlyIntegerWrapper(this, "score", 0);
	/** 神秘盒等需要额外随机的道具效果 */
	private final Random effectRandom = new Random();
	private final Runnable refreshSceneCallback = new Runnable() {
		@Override
		public void run() {
			refreshScene();
		}
	};
	private IntConsumer onGameOver = new IntConsumer() {
		@Override
		public void accept(int finishedScore) {
		}
	};
	private Runnable onReturnToMenu = new Runnable() {
		@Override
		public void run() {
		}
	};
	private Runnable onRestartGame = new Runnable() {
		@Override
		public void run() {
			restartGame();
		}
	};
	/** 本局地图随机种子，影响车道排列、障碍与道具分布 */
	private long mapSeed = new Random().nextLong();
	/** 无敌效果结束时间（纳秒时间戳，{@link PropType#STAR} / 螺旋桨） */
	private long invincibleUntilNanos;
	/** 螺旋桨起飞时刻，用于抬升动画 */
	private long flightStartNanos;
	/** 螺旋桨飞行结束时间 */
	private long flightUntilNanos;
	/** 纸袋反向操控结束时间 */
	private long reverseControlsUntilNanos;
	/** 时钟交通控制结束时间 */
	private long trafficControlUntilNanos;
	private long clockSoundUntilNanos;
	private long invincibleSoundUntilNanos;
	private long propellerSoundUntilNanos;
	/** 时钟效果下的交通速度倍率（加速为 0，减速为 {@link #TRAFFIC_SLOW_MULTIPLIER}） */
	private double trafficEffectMultiplier = 1;

	/** 相机世界坐标 Y（向上为负车道方向） */
	private double cameraY;
	/** 玩家出生列，用于起始区清障与安全路径 */
	private int startingColumn;
	private long lastTrafficUpdateNanos;
	private boolean playerInitialized;
	private boolean gameOver;
	private boolean paused;
	/** 玩家已到达的最前方（最小）车道，用于计分 */
	private int farthestForwardLane = STARTING_AREA_BOTTOM_LANE;
	/** 历史最高分，由 {@link GameLauncher} 注入 */
	private int highScore;

	/** 初始化 Canvas、UI、输入监听，并启动交通动画循环。 */
	public InfiniteMapPane() {
		laneGenerator = new LaneGenerator(mapSeed);
		trafficAnimation = new AnimationTimer() {
			@Override
			public void handle(long now) {
				handleTrafficFrame(now);
			}
		};

		createScoreLabel();
		createDifficultyLabel();
		createGameOverOverlay();
		getChildren().addAll(canvas, player, scoreLabel, difficultyLabel, gameOverOverlay);
		canvas.widthProperty().bind(widthProperty());
		canvas.heightProperty().bind(heightProperty());
		gameOverOverlay.prefWidthProperty().bind(widthProperty());
		gameOverOverlay.prefHeightProperty().bind(heightProperty());

		widthProperty().addListener((observable, oldValue, newValue) -> refreshScene());
		heightProperty().addListener((observable, oldValue, newValue) -> refreshScene());

		setFocusTraversable(true);
		setOnMouseClicked(event -> requestFocus());
		setOnKeyPressed(this::handleKeyPressed);
		trafficAnimation.start();
	}

	/** 当前分数的只读绑定属性，供外部 HUD 监听。 */
	public ReadOnlyIntegerProperty scoreProperty() {
		return score.getReadOnlyProperty();
	}

	/** 当前分数。 */
	public int getScore() {
		return score.get();
	}

	/** 本局是否已 Game Over。 */
	public boolean isGameOver() {
		return gameOver;
	}

	/** 游戏结束时回调，参数为最终分数。 */
	public void setOnGameOver(IntConsumer onGameOver) {
		if (onGameOver != null) {
			this.onGameOver = onGameOver;
		}
	}

	/** Game Over 面板「返回主菜单」按钮回调。 */
	public void setOnReturnToMenu(Runnable onReturnToMenu) {
		if (onReturnToMenu != null) {
			this.onReturnToMenu = onReturnToMenu;
		}
	}

	/** Game Over 面板「重新开始」及 R 键重开回调。 */
	public void setOnRestartGame(Runnable onRestartGame) {
		if (onRestartGame != null) {
			this.onRestartGame = onRestartGame;
		}
	}

	/** 注入历史最高分，用于 Game Over 面板展示。 */
	public void setHighScore(int highScore) {
		this.highScore = Math.max(0, highScore);
		updateHighScoreLabel();
	}

	/** 是否显示面板内置分数标签（{@link GameLauncher} 使用外部 HUD 时可隐藏）。 */
	public void setScoreLabelVisible(boolean visible) {
		scoreLabel.setVisible(visible);
	}

	/** 是否显示难度等级标签。 */
	public void setDifficultyLabelVisible(boolean visible) {
		difficultyLabel.setVisible(visible);
	}

	/**
	 * 暂停或恢复游戏。暂停时停止道具循环音效；
	 * 恢复时重置交通帧计时并重新请求焦点。
	 */
	public void setPaused(boolean paused) {
		this.paused = paused;
		if (paused) {
			SoundEffects.stopGameEffectLoops();
			return;
		}

		updateActiveLoopingSounds(System.nanoTime());
		lastTrafficUpdateNanos = 0;
		requestFocus();
	}

	// --- UI 构建 ---

	private void createScoreLabel() {
		scoreLabel.getStyleClass().add("score-label");
		scoreLabel.setManaged(false);
		scoreLabel.setMouseTransparent(true);
		scoreLabel.setLayoutX(18);
		scoreLabel.setLayoutY(18);
		updateScoreLabels();
	}

	private void createDifficultyLabel() {
		difficultyLabel.getStyleClass().add("difficulty-label");
		difficultyLabel.setManaged(false);
		difficultyLabel.setMouseTransparent(true);
		difficultyLabel.setMinSize(260, 42);
		difficultyLabel.setPrefSize(260, 42);
		difficultyLabel.setMaxSize(260, 42);
		difficultyLabel.resize(260, 42);
		difficultyLabel.setAlignment(Pos.CENTER);
		difficultyLabel.setLayoutY(18);
		difficultyLabel.layoutXProperty().bind(widthProperty().subtract(difficultyLabel.widthProperty()).divide(2));
		updateDifficultyLabel();
	}

	private void createGameOverOverlay() {
		gameOverOverlay.getStyleClass().add("game-over-overlay");
		gameOverOverlay.setVisible(false);
		gameOverOverlay.setManaged(false);

		Label eyebrowLabel = new Label("RUN ENDED");
		eyebrowLabel.getStyleClass().add("game-over-eyebrow");

		Label titleLabel = new Label("Game Over");
		titleLabel.getStyleClass().add("game-over-title");

		gameOverReasonLabel.getStyleClass().add("game-over-reason");
		gameOverReasonLabel.setText("You hit a dangerous obstacle.");
		gameOverReasonLabel.setWrapText(true);
		gameOverReasonLabel.setMaxWidth(430);

		Label scoreCaptionLabel = new Label("FINAL SCORE");
		scoreCaptionLabel.getStyleClass().add("game-over-score-caption");

		ImageView scoreBadgeImage = new ImageView(loadImage("/pictures/score_badge.png"));
		scoreBadgeImage.setFitWidth(340);
		scoreBadgeImage.setPreserveRatio(true);

		gameOverScoreLabel.getStyleClass().add("game-over-score-value");
		gameOverScoreLabel.setMinWidth(140);
		gameOverScoreLabel.setAlignment(Pos.CENTER_RIGHT);
		updateScoreLabels();

		StackPane scoreBadge = new StackPane(scoreBadgeImage, gameOverScoreLabel);
		scoreBadge.getStyleClass().add("game-over-score-badge");
		scoreBadge.setMinSize(340, 115);
		scoreBadge.setPrefSize(340, 115);
		scoreBadge.setMaxSize(340, 115);
		StackPane.setAlignment(gameOverScoreLabel, Pos.CENTER_RIGHT);
		StackPane.setMargin(gameOverScoreLabel, new javafx.geometry.Insets(0, 34, 0, 126));

		Label highScoreCaptionLabel = new Label("BEST SCORE");
		highScoreCaptionLabel.getStyleClass().add("game-over-high-score-caption");

		gameOverHighScoreLabel.getStyleClass().add("game-over-high-score-value");
		updateHighScoreLabel();

		HBox highScoreRow = new HBox(10, highScoreCaptionLabel, gameOverHighScoreLabel);
		highScoreRow.getStyleClass().add("game-over-high-score");
		highScoreRow.setAlignment(Pos.CENTER);

		Label hintLabel = new Label("Press R to restart");
		hintLabel.getStyleClass().add("game-over-hint");

		Button restartButton = new Button("Restart");
		restartButton.getStyleClass().add("game-over-button");
		restartButton.setFocusTraversable(false);
		addButtonSound(restartButton);
		restartButton.setOnAction(event -> onRestartGame.run());

		Button menuButton = new Button("Main Menu");
		menuButton.getStyleClass().addAll("game-over-button", "game-over-button-secondary");
		menuButton.setFocusTraversable(false);
		addButtonSound(menuButton);
		menuButton.setOnAction(event -> onReturnToMenu.run());

		HBox buttonRow = new HBox(12, restartButton, menuButton);
		buttonRow.getStyleClass().add("game-over-button-row");
		buttonRow.setAlignment(Pos.CENTER);

		VBox panel = new VBox(12, eyebrowLabel, titleLabel, gameOverReasonLabel, scoreCaptionLabel, scoreBadge, highScoreRow, hintLabel, buttonRow);
		panel.getStyleClass().add("game-over-panel");
		panel.setAlignment(Pos.CENTER);
		panel.setPrefWidth(520);
		panel.setMaxWidth(520);
		panel.setMaxHeight(Region.USE_PREF_SIZE);

		gameOverOverlay.getChildren().add(panel);
	}

	private void addButtonSound(Button button) {
		button.addEventFilter(ActionEvent.ACTION, event -> SoundEffects.play(SoundEffects.Sound.BUTTON));
	}

	// --- 资源加载 ---

	private Image loadImage(String resourcePath) {
		URL url = getClass().getResource(resourcePath);
		if (url == null) {
			throw new IllegalArgumentException("Cannot find image: " + resourcePath);
		}
		return new Image(url.toExternalForm());
	}

	private CroppedSprite createCroppedSprite(String resourcePath) {
		Image image = loadImage(resourcePath);
		return CroppedSprite.fromVisiblePixels(image);
	}

	private Map<ConstructionObstacleType, CroppedSprite> createConstructionObstacleSprites() {
		Map<ConstructionObstacleType, CroppedSprite> sprites = new EnumMap<>(ConstructionObstacleType.class);
		sprites.put(ConstructionObstacleType.ELECTRIC_GRID, createCroppedSprite("/pictures/electric_grid.png"));
		sprites.put(ConstructionObstacleType.DIRT_PILE, createCroppedSprite("/pictures/dirt_pile.png"));
		return sprites;
	}

	private Map<PropType, CroppedSprite> createPropSprites() {
		Map<PropType, CroppedSprite> sprites = new EnumMap<>(PropType.class);
		sprites.put(PropType.COIN, createCroppedSprite("/pictures/props/coin.png"));
		sprites.put(PropType.MYSTERY_BOX, createCroppedSprite("/pictures/props/mystery_box.png"));
		sprites.put(PropType.CLOCK, createCroppedSprite("/pictures/props/clock.png"));
		sprites.put(PropType.STAR, createCroppedSprite("/pictures/props/star.png"));
		sprites.put(PropType.PAPER_BAG, createCroppedSprite("/pictures/props/paper_bag.png"));
		sprites.put(PropType.PROPELLER, createCroppedSprite("/pictures/props/propeller.png"));
		return sprites;
	}

	// --- 交通更新 ---

	/** {@link AnimationTimer} 每帧入口：更新车辆/列车并触发重绘。 */
	private void handleTrafficFrame(long now) {
		if (paused) {
			lastTrafficUpdateNanos = now;
			return;
		}

		if (lastTrafficUpdateNanos == 0) {
			lastTrafficUpdateNanos = now;
			refreshScene();
			return;
		}

		double deltaSeconds = Math.min(0.05, (now - lastTrafficUpdateNanos) / 1_000_000_000.0);
		lastTrafficUpdateNanos = now;
		if (!gameOver) {
			updateTraffic(deltaSeconds * getTrafficSpeedMultiplier(now));
			refreshScene();
		}
	}

	private double getTrafficSpeedMultiplier(long now) {
		return now < trafficControlUntilNanos ? trafficEffectMultiplier : 1;
	}

	private void updateTraffic(double deltaSeconds) {
		if (getWidth() <= 0 || getHeight() <= 0) {
			return;
		}

		int firstLane = (int) Math.floor(cameraY / TILE_SIZE) - 4;
		int lastLane = firstLane + (int) Math.ceil(getHeight() / TILE_SIZE) + 8;
		for (int lane = firstLane; lane <= lastLane; lane++) {
			LaneType laneType = getLaneType(lane);
			if (laneType == LaneType.ROAD) {
				getRoadTrafficState(lane).update(deltaSeconds * getDifficultyRoadSpeedMultiplier(), getWidth());
			} else if (laneType == LaneType.TRACK) {
				getTrackTrafficState(lane).update(deltaSeconds, getWidth(), cameraY, getHeight());
			}
		}

		clearDistantTrafficStates(firstLane, lastLane);
	}

	private void clearDistantTrafficStates(int firstLane, int lastLane) {
		int keepFirstLane = firstLane - 20;
		int keepLastLane = lastLane + 20;
		removeDistantTrafficStates(roadTrafficStates, keepFirstLane, keepLastLane);
		removeDistantTrafficStates(trackTrafficStates, keepFirstLane, keepLastLane);
	}

	private void removeDistantTrafficStates(Map<Integer, ?> trafficStates, int keepFirstLane, int keepLastLane) {
		Iterator<Integer> iterator = trafficStates.keySet().iterator();
		while (iterator.hasNext()) {
			int lane = iterator.next();
			if (lane < keepFirstLane || lane > keepLastLane) {
				iterator.remove();
			}
		}
	}

	// --- 输入与移动 ---

	private void handleKeyPressed(KeyEvent event) {
		initializePlayerIfNeeded();
		if (paused) {
			event.consume();
			return;
		}

		if (gameOver) {
			if (event.getCode() == KeyCode.R || event.getCode() == KeyCode.ENTER || event.getCode() == KeyCode.SPACE) {
				onRestartGame.run();
			}
			event.consume();
			return;
		}

		if (player.isJumping()) {
			event.consume();
			return;
		}

		long now = System.nanoTime();
		KeyCode code = event.getCode();
		MoveDirection direction = getMoveDirection(code);
		if (direction == null) {
			return;
		}
		if (isReverseControlsActive(now)) {
			direction = direction.opposite();
		}

		double targetWorldX = player.getGridWorldX() + direction.columnDelta * TILE_SIZE;
		double targetWorldY = player.getGridWorldY() + direction.laneDelta * TILE_SIZE;
		if (!isWithinMoveBounds(targetWorldX, targetWorldY)) {
			event.consume();
			return;
		}

		boolean blockedByStaticObstacle = !isFlightActive(now) && isStaticObstacleAt(targetWorldX, targetWorldY);
		boolean moved = blockedByStaticObstacle
				? bumpPlayer(direction)
				: movePlayer(direction);

		if (moved) {
			SoundEffects.play(SoundEffects.Sound.JUMP);
			if (!blockedByStaticObstacle) {
				updateScoreForTargetLane(targetWorldY);
				collectPropAt(targetWorldX, targetWorldY, now);
			}
			refreshScene();
			event.consume();
		}
	}

	private boolean isReverseControlsActive(long now) {
		return now < reverseControlsUntilNanos;
	}

	private boolean isInvincibleActive(long now) {
		return now < invincibleUntilNanos;
	}

	private boolean isFlightActive(long now) {
		return now < flightUntilNanos;
	}

	// --- 计分与难度 ---

	/** 向前推进时，按跨越的车道数累加分数。 */
	private void updateScoreForTargetLane(double targetWorldY) {
		int targetLane = getLaneIndex(targetWorldY);
		if (targetLane < farthestForwardLane) {
			addScore(farthestForwardLane - targetLane);
			farthestForwardLane = targetLane;
		}
	}

	private void addScore(int points) {
		if (points <= 0) {
			return;
		}
		score.set(score.get() + points);
		updateScoreLabels();
	}

	private void updateScoreLabels() {
		String scoreText = "Score: " + getScore();
		scoreLabel.setText(scoreText);
		updateDifficultyLabel();
		gameOverScoreLabel.setText(Integer.toString(getScore()));
	}

	private void updateDifficultyLabel() {
		DifficultyLevel difficultyLevel = getCurrentDifficultyLevel();
		difficultyLabel.setText("Difficulty: Lv. "
				+ difficultyLevel.getLevelNumber()
				+ " - "
				+ difficultyLevel.getDisplayName());
		difficultyLabel.getStyleClass().removeAll(
				"difficulty-level-1",
				"difficulty-level-2",
				"difficulty-level-3",
				"difficulty-level-4");
		difficultyLabel.getStyleClass().add(difficultyLevel.getStyleClass());
	}

	private DifficultyLevel getCurrentDifficultyLevel() {
		return DifficultyLevel.forScore(getScore());
	}

	private double getDifficultyRoadSpeedMultiplier() {
		return getCurrentDifficultyLevel().getRoadSpeedMultiplier();
	}

	private double getCurrentPropSpawnChance(int lane) {
		return getDifficultyLevelForLane(lane).adjustPropChance(PROP_SPAWN_CHANCE);
	}

	private double getDifficultyAdjustedChance(int lane, double baseChance, double maxChance) {
		return getDifficultyLevelForLane(lane).adjustObstacleChance(baseChance, maxChance);
	}

	private DifficultyLevel getDifficultyLevelForLane(int lane) {
		int progressScore = Math.max(0, STARTING_AREA_BOTTOM_LANE - lane);
		return DifficultyLevel.forScore(progressScore);
	}

	// --- 道具 ---

	private void updateHighScoreLabel() {
		gameOverHighScoreLabel.setText(Integer.toString(highScore));
	}

	/** 玩家落点若有未拾取道具，则标记已拾取并触发效果。 */
	private void collectPropAt(double worldX, double worldY, long now) {
		int lane = getLaneIndex(worldY);
		int column = getColumnIndex(worldX);
		long propCellKey = createPropCellKey(lane, column);
		if (collectedPropCells.contains(propCellKey)) {
			return;
		}

		PropType propType = getPropTypeAt(lane, column);
		if (propType == null) {
			return;
		}

		collectedPropCells.add(propCellKey);
		playPropPickupSound(propType);
		applyPropEffect(propType, now);
	}

	private void playPropPickupSound(PropType propType) {
		switch (propType) {
		case COIN:
			SoundEffects.play(SoundEffects.Sound.COIN);
			break;
		case MYSTERY_BOX:
			SoundEffects.play(SoundEffects.Sound.MYSTERY_BOX);
			break;
		case CLOCK:
		case STAR:
		case PAPER_BAG:
		case PROPELLER:
			SoundEffects.play(SoundEffects.Sound.PROP_PICKUP);
			break;
		}
	}

	private PropType getPropTypeAt(int lane, int column) {
		if (collectedPropCells.contains(createPropCellKey(lane, column)) || !canPlacePropAt(lane, column)) {
			return null;
		}

		Random propRandom = createPropRandom(lane, column);
		if (propRandom.nextDouble() >= getCurrentPropSpawnChance(lane)) {
			return null;
		}
		return choosePropType(propRandom);
	}

	private boolean canPlacePropAt(int lane, int column) {
		LaneType laneType = getLaneType(lane);
		switch (laneType) {
		case GRASSLAND:
			return !shouldGenerateTree(lane, column) && !isStartingAreaClearCell(lane, column);
		case CONSTRUCTION:
			return !hasConstructionObjectAt(lane, column);
		case ROAD:
		case TRACK:
			return true;
		default:
			return false;
		}
	}

	private PropType choosePropType(Random random) {
		int pick = random.nextInt(PropType.TOTAL_WEIGHT);
		int cumulativeWeight = 0;
		for (PropType propType : PropType.values()) {
			cumulativeWeight += propType.weight;
			if (pick < cumulativeWeight) {
				return propType;
			}
		}
		return PropType.COIN;
	}

	/** 应用道具效果；神秘盒会递归抽取 {@link PropType#randomEffect}。 */
	private void applyPropEffect(PropType propType, long now) {
		switch (propType) {
		case COIN:
			addScore(1);
			break;
		case MYSTERY_BOX:
			applyPropEffect(PropType.randomEffect(effectRandom), now);
			break;
		case CLOCK:
			trafficEffectMultiplier = effectRandom.nextBoolean() ? 0 : TRAFFIC_SLOW_MULTIPLIER;
			trafficControlUntilNanos = now + SHORT_EFFECT_NANOS;
			clockSoundUntilNanos = trafficControlUntilNanos;
			SoundEffects.startLoop(SoundEffects.Sound.CLOCK);
			break;
		case STAR:
			long effectUntilNanos = now + SHORT_EFFECT_NANOS;
			invincibleUntilNanos = Math.max(invincibleUntilNanos, effectUntilNanos);
			invincibleSoundUntilNanos = Math.max(invincibleSoundUntilNanos, effectUntilNanos);
			SoundEffects.startLoop(SoundEffects.Sound.INVINCIBLE);
			break;
		case PAPER_BAG:
			reverseControlsUntilNanos = now + REVERSE_CONTROLS_NANOS;
			break;
		case PROPELLER:
			flightStartNanos = now;
			flightUntilNanos = now + SHORT_EFFECT_NANOS;
			propellerSoundUntilNanos = flightUntilNanos;
			invincibleUntilNanos = Math.max(invincibleUntilNanos, flightUntilNanos);
			SoundEffects.startLoop(SoundEffects.Sound.PROPELLER);
			break;
		}
	}

	private void updateActiveLoopingSounds(long now) {
		if (paused || gameOver) {
			SoundEffects.stopGameEffectLoops();
			return;
		}

		updateLoopingSound(SoundEffects.Sound.CLOCK, now < clockSoundUntilNanos);
		updateLoopingSound(SoundEffects.Sound.INVINCIBLE, now < invincibleSoundUntilNanos);
		updateLoopingSound(SoundEffects.Sound.PROPELLER, now < propellerSoundUntilNanos);
		updateLoopingSound(SoundEffects.Sound.ELECTRIC_GRID, isElectricGridNearPlayer());
	}

	private void updateLoopingSound(SoundEffects.Sound sound, boolean active) {
		if (active) {
			SoundEffects.startLoop(sound);
		} else {
			SoundEffects.stopLoop(sound);
		}
	}

	private boolean isElectricGridNearPlayer() {
		if (!playerInitialized) {
			return false;
		}

		int playerLane = getLaneIndex(player.getGridWorldY());
		int playerColumn = getColumnIndex(player.getGridWorldX());
		for (int lane = playerLane - ELECTRIC_GRID_SOUND_RADIUS_CELLS; lane <= playerLane + ELECTRIC_GRID_SOUND_RADIUS_CELLS; lane++) {
			for (int column = playerColumn - ELECTRIC_GRID_SOUND_RADIUS_CELLS; column <= playerColumn + ELECTRIC_GRID_SOUND_RADIUS_CELLS; column++) {
				if (isElectricGridAt(lane, column)) {
					return true;
				}
			}
		}
		return false;
	}

	private Random createPropRandom(int lane, int column) {
		long laneSeed = lane * 0x9E3779B97F4A7C15L;
		long columnSeed = column * 0xBF58476D1CE4E5B9L;
		return new Random(mapSeed ^ laneSeed ^ columnSeed ^ 0xD1B54A32D192ED03L);
	}

	/** 将 (lane, column) 编码为 {@link #collectedPropCells} 的去重键。 */
	private long createPropCellKey(int lane, int column) {
		return ((long) lane << 32) ^ (column & 0xffffffffL);
	}

	private MoveDirection getMoveDirection(KeyCode code) {
		switch (code) {
		case UP:
		case W:
			return MoveDirection.UP;
		case DOWN:
		case S:
			return MoveDirection.DOWN;
		case LEFT:
		case A:
			return MoveDirection.LEFT;
		case RIGHT:
		case D:
			return MoveDirection.RIGHT;
		default:
			return null;
		}
	}

	private boolean movePlayer(MoveDirection direction) {
		switch (direction) {
		case UP:
			return player.moveUp(refreshSceneCallback);
		case DOWN:
			return player.moveDown(refreshSceneCallback);
		case LEFT:
			return player.moveLeft(refreshSceneCallback);
		case RIGHT:
			return player.moveRight(getWidth(), refreshSceneCallback);
		default:
			return false;
		}
	}

	private boolean bumpPlayer(MoveDirection direction) {
		switch (direction) {
		case UP:
			return player.bumpUp(refreshSceneCallback);
		case DOWN:
			return player.bumpDown(refreshSceneCallback);
		case LEFT:
			return player.bumpLeft(refreshSceneCallback);
		case RIGHT:
			return player.bumpRight(refreshSceneCallback);
		default:
			return false;
		}
	}

	private boolean isWithinMoveBounds(double targetWorldX, double targetWorldY) {
		return targetWorldX >= 0
				&& targetWorldX + TILE_SIZE <= getWidth()
				&& targetWorldY <= STARTING_AREA_BOTTOM_LANE * TILE_SIZE;
	}

	// --- 障碍生成（确定性随机） ---

	private boolean isStaticObstacleAt(double worldX, double worldY) {
		int lane = getLaneIndex(worldY);
		int column = getColumnIndex(worldX);
		switch (getLaneType(lane)) {
		case GRASSLAND:
			return shouldGenerateTree(lane, column);
		case CONSTRUCTION:
			return shouldGenerateDirtPile(lane, column);
		case ROAD:
		case TRACK:
		default:
			return false;
		}
	}

	private boolean shouldGenerateTree(int lane, int column) {
		if (isStartingAreaClearCell(lane, column)) {
			return false;
		}

		if (isSafeRouteCell(lane, column) || isPlayerGridCell(lane, column)) {
			return false;
		}

		double treeChance = isStartingAreaLane(lane)
				? STARTING_TREE_CHANCE
				: getDifficultyAdjustedChance(lane, TREE_CHANCE, 0.74);
		return createCellRandom(lane, column).nextDouble() < treeChance;
	}

	private boolean hasConstructionObjectAt(int lane, int column) {
		return isElectricGridAt(lane, column) || shouldGenerateDirtPile(lane, column);
	}

	private boolean shouldGenerateDirtPile(int lane, int column) {
		if (getLaneType(lane) != LaneType.CONSTRUCTION) {
			return false;
		}

		if (isElectricGridAt(lane, column)) {
			return false;
		}
		if (isSafeRouteCell(lane, column) || isPlayerGridCell(lane, column)) {
			return false;
		}
		return createConstructionDirtRandom(lane, column).nextDouble() < getDifficultyAdjustedChance(lane, DIRT_PILE_CHANCE, 0.68);
	}

	/**
	 * 电网占 2×2 格，以左上角锚点 (lane, column) 判定。
	 * 查询任意格时检查其可能归属的四个锚点。
	 */
	private boolean isElectricGridAt(int lane, int column) {
		if (getLaneType(lane) != LaneType.CONSTRUCTION) {
			return false;
		}

		for (int anchorLane = lane - 1; anchorLane <= lane; anchorLane++) {
			for (int anchorColumn = column - 1; anchorColumn <= column; anchorColumn++) {
				if (anchorColumn >= 0 && shouldGenerateElectricGridAnchor(anchorLane, anchorColumn)) {
					return true;
				}
			}
		}
		return false;
	}

	private boolean shouldGenerateElectricGridAnchor(int lane, int column) {
		if (column < 0 || getLaneType(lane) != LaneType.CONSTRUCTION || getLaneType(lane + 1) != LaneType.CONSTRUCTION) {
			return false;
		}
		if (electricGridWouldBlockSafeRoute(lane, column)) {
			return false;
		}
		return createElectricGridRandom(lane, column).nextDouble() < getDifficultyAdjustedChance(lane, ELECTRIC_GRID_ANCHOR_CHANCE, 0.16);
	}

	private boolean electricGridWouldBlockSafeRoute(int anchorLane, int anchorColumn) {
		for (int lane = anchorLane; lane <= anchorLane + 1; lane++) {
			for (int column = anchorColumn; column <= anchorColumn + 1; column++) {
				if (isSafeRouteCell(lane, column)) {
					return true;
				}
			}
		}
		return false;
	}

	private boolean isPlayerGridCell(int lane, int column) {
		return playerInitialized
				&& lane == getLaneIndex(player.getGridWorldY())
				&& column == getColumnIndex(player.getGridWorldX());
	}

	/** 该格是否落在 {@link SafePathGenerator} 保证的可通行路径上。 */
	private boolean isSafeRouteCell(int lane, int column) {
		return safePathGenerator.isSafeRouteCell(
				lane,
				column,
				getPlayableColumnCount(),
				playerInitialized ? startingColumn : getCenterColumn(),
				mapSeed);
	}

	private int getPlayableColumnCount() {
		return Math.max(1, (int) Math.floor(getWidth() / TILE_SIZE));
	}

	private boolean isStartingAreaClearCell(int lane, int column) {
		if (!isStartingAreaLane(lane)) {
			return false;
		}

		int clearColumn = playerInitialized ? startingColumn : getCenterColumn();
		if (lane >= -1 && Math.abs(column - clearColumn) <= STARTING_CLEAR_COLUMN_RADIUS) {
			return true;
		}
		return Math.abs(column - clearColumn) <= 1;
	}

	// --- 游戏状态 ---

	/** 重置种子、交通、道具与计时器，开始新一局。 */
	public void restartGame() {
		SoundEffects.stopGameEffectLoops();
		gameOver = false;
		gameOverOverlay.setVisible(false);
		gameOverOverlay.setManaged(false);
		score.set(0);
		farthestForwardLane = STARTING_AREA_BOTTOM_LANE;
		updateScoreLabels();
		mapSeed = new Random().nextLong();
		laneGenerator.reset(mapSeed);
		safePathGenerator.reset();
		roadTrafficStates.clear();
		trackTrafficStates.clear();
		collectedPropCells.clear();
		lastTrafficUpdateNanos = 0;
		invincibleUntilNanos = 0;
		flightStartNanos = 0;
		flightUntilNanos = 0;
		reverseControlsUntilNanos = 0;
		trafficControlUntilNanos = 0;
		clockSoundUntilNanos = 0;
		invincibleSoundUntilNanos = 0;
		propellerSoundUntilNanos = 0;
		trafficEffectMultiplier = 1;
		playerInitialized = false;
		initializePlayerIfNeeded();
		refreshScene();
		if (!paused) {
			SoundEffects.startAmbientLoop();
		}
		requestFocus();
	}

	/** 触发 Game Over overlay 并通知 {@link #onGameOver}。 */
	private void showGameOver(String reason) {
		if (gameOver) {
			return;
		}

		gameOver = true;
		SoundEffects.stopGameEffectLoops();
		SoundEffects.stopAmbientLoop();
		SoundEffects.play(SoundEffects.Sound.HIT);
		gameOverReasonLabel.setText(reason);
		onGameOver.accept(getScore());
		updateScoreLabels();
		gameOverOverlay.setManaged(true);
		gameOverOverlay.setVisible(true);
		gameOverOverlay.toFront();
	}

	/** 检测与车辆、列车或电网的致命碰撞；无敌/飞行中返回 {@code null}。 */
	private String getDeadlyCollisionReason() {
		long now = System.nanoTime();
		if (isInvincibleActive(now) || isFlightActive(now)) {
			return null;
		}

		int lane = getLaneIndex(player.getGridWorldY());
		int column = getColumnIndex(player.getGridWorldX());
		LaneType laneType = getLaneType(lane);
		switch (laneType) {
		case ROAD:
			return isPlayerHitByCar(lane) ? "You were hit by a car. Game over." : null;
		case TRACK:
			return isPlayerHitByTrain(lane) ? "You were hit by a train. Game over." : null;
		case CONSTRUCTION:
			return isElectricGridAt(lane, column) ? "You stepped onto an electric grid. Game over." : null;
		case GRASSLAND:
		default:
			return null;
		}
	}

	private boolean isPlayerHitByCar(int lane) {
		RoadTrafficState roadTraffic = roadTrafficStates.get(lane);
		if (roadTraffic == null) {
			return false;
		}

		double playerX = player.getGridWorldX() + PLAYER_HITBOX_INSET;
		double playerY = player.getGridWorldY() + PLAYER_HITBOX_INSET;
		double playerSize = TILE_SIZE - PLAYER_HITBOX_INSET * 2;
		for (MovingVehicle car : roadTraffic.cars) {
			double carFullY = lane * TILE_SIZE + (TILE_SIZE - RoadTrafficState.CAR_HEIGHT) / 2;
			boolean movingRight = roadTraffic.direction == TrafficDirection.RIGHT;
			double carX = car.sprite.targetX(car.x, RoadTrafficState.CAR_WIDTH, movingRight);
			double carY = car.sprite.targetY(carFullY, RoadTrafficState.CAR_HEIGHT);
			double carWidth = car.sprite.targetWidth(RoadTrafficState.CAR_WIDTH);
			double carHeight = car.sprite.targetHeight(RoadTrafficState.CAR_HEIGHT);
			if (intersects(playerX, playerY, playerSize, playerSize, carX, carY, carWidth, carHeight)) {
				return true;
			}
		}

		return false;
	}

	private boolean isPlayerHitByTrain(int lane) {
		TrackTrafficState trackTraffic = trackTrafficStates.get(lane);
		if (trackTraffic == null) {
			return false;
		}

		double playerX = player.getGridWorldX() + PLAYER_HITBOX_INSET;
		double playerY = player.getGridWorldY() + PLAYER_HITBOX_INSET;
		double playerSize = TILE_SIZE - PLAYER_HITBOX_INSET * 2;
		for (MovingTrain train : trackTraffic.trains) {
			double trainX = train.x;
			double trainY = lane * TILE_SIZE + (TILE_SIZE - TrackTrafficState.TRAIN_HEIGHT) / 2;
			if (intersects(playerX, playerY, playerSize, playerSize, trainX, trainY, TrackTrafficState.TRAIN_WIDTH, TrackTrafficState.TRAIN_HEIGHT)) {
				return true;
			}
		}

		return false;
	}

	private boolean intersects(double firstX, double firstY, double firstWidth, double firstHeight,
			double secondX, double secondY, double secondWidth, double secondHeight) {
		return firstX < secondX + secondWidth
				&& firstX + firstWidth > secondX
				&& firstY < secondY + secondHeight
				&& firstY + firstHeight > secondY;
	}

	private int getLaneIndex(double worldY) {
		return (int) Math.floor(worldY / TILE_SIZE);
	}

	private int getColumnIndex(double worldX) {
		return (int) Math.floor(worldX / TILE_SIZE);
	}

	// --- 渲染与相机 ---

	/**
	 * 单帧场景刷新：更新相机、重绘 Canvas、同步玩家位置与飞行视觉，
	 * 并在静止时检测致命碰撞。
	 */
	private void refreshScene() {
		initializePlayerIfNeeded();
		long now = System.nanoTime();
		updateCamera();
		draw();
		updatePlayerFlightVisual(now);
		player.updateScreenPosition(cameraY);
		player.toFront();
		if (scoreLabel.isVisible()) {
			scoreLabel.toFront();
		}
		if (difficultyLabel.isVisible()) {
			difficultyLabel.toFront();
		}
		if (!gameOver && playerInitialized && !player.isJumping()) {
			String gameOverReason = getDeadlyCollisionReason();
			if (gameOverReason != null) {
				showGameOver(gameOverReason);
			}
		}
		updateActiveLoopingSounds(now);
		if (gameOver) {
			gameOverOverlay.toFront();
		}
	}

	private void initializePlayerIfNeeded() {
		if (playerInitialized || getWidth() <= 0) {
			return;
		}

		startingColumn = getCenterColumn();
		player.setWorldPosition(startingColumn * TILE_SIZE, STARTING_AREA_BOTTOM_LANE * TILE_SIZE);
		playerInitialized = true;
	}

	/** 相机跟随玩家向上推进，但不低于起始区下边界。 */
	private void updateCamera() {
		double height = getHeight();
		if (height <= 0) {
			cameraY = 0;
			return;
		}
		double followCameraY = player.getCameraAnchorWorldY() - height * PLAYER_SCREEN_Y_RATIO;
		double backBoundaryCameraY = (STARTING_AREA_BOTTOM_LANE + 1) * TILE_SIZE - height;
		cameraY = Math.min(followCameraY, backBoundaryCameraY);
	}

	private int getCenterColumn() {
		return Math.max(0, (int) Math.floor(getWidth() / TILE_SIZE / 2));
	}

	private LaneType getLaneType(int laneIndex) {
		return laneGenerator.getLaneType(laneIndex);
	}

	private boolean isStartingAreaLane(int laneIndex) {
		return laneGenerator.isStartingAreaLane(laneIndex);
	}

	/** 将可见车道背景、道具、车辆与静态障碍绘制到 Canvas。 */
	private void draw() {
		double width = canvas.getWidth();
		double height = canvas.getHeight();
		if (width <= 0 || height <= 0) {
			return;
		}

		GraphicsContext graphics = canvas.getGraphicsContext2D();
		graphics.setFill(Color.rgb(25, 30, 34));
		graphics.fillRect(0, 0, width, height);

		int firstLane = (int) Math.floor(cameraY / TILE_SIZE) - 1;
		int visibleLaneCount = (int) Math.ceil(height / TILE_SIZE) + 3;
		int visibleColumnCount = (int) Math.ceil(width / TILE_SIZE) + 2;

		for (int lane = firstLane; lane < firstLane + visibleLaneCount; lane++) {
			double y = lane * TILE_SIZE - cameraY;
			LaneType laneType = getLaneType(lane);
			Image image = getLaneImage(laneType);
			for (int column = 0; column < visibleColumnCount; column++) {
				double x = column * TILE_SIZE;
				graphics.drawImage(image, x, y, TILE_SIZE, TILE_SIZE);
			}
		}

		int objectFirstLane = firstLane - 1;
		int objectLaneCount = visibleLaneCount + 2;
		for (int lane = objectFirstLane; lane < objectFirstLane + objectLaneCount; lane++) {
			double y = lane * TILE_SIZE - cameraY;
			LaneType laneType = getLaneType(lane);
			drawLaneProps(graphics, lane, visibleColumnCount, y);
			drawLaneObjects(graphics, lane, laneType, visibleColumnCount, y);
		}
	}

	private void updatePlayerFlightVisual(long now) {
		double flightOffset = getFlightVisualOffset(now);
		player.setFlying(isFlightActive(now) || flightOffset > 0);
		player.setBoxed(isReverseControlsActive(now));
		player.setFlightVisualOffset(flightOffset);
	}

	private double getFlightVisualOffset(long now) {
		if (flightStartNanos <= 0 || now >= flightUntilNanos) {
			return 0;
		}

		double takeoffProgress = Math.min(1.0, (now - flightStartNanos) / (double) FLIGHT_TAKEOFF_NANOS);
		double landingProgress = Math.min(1.0, (flightUntilNanos - now) / (double) FLIGHT_LANDING_NANOS);
		double liftProgress = smoothStep(Math.min(takeoffProgress, landingProgress));
		double bob = Math.sin((now - flightStartNanos) / 140_000_000.0) * FLIGHT_HOVER_BOB;
		return Math.max(0, FLIGHT_VISUAL_HEIGHT * liftProgress + bob * liftProgress);
	}

	private double smoothStep(double progress) {
		return progress * progress * (3 - 2 * progress);
	}

	private void drawLaneProps(GraphicsContext graphics, int lane, int visibleColumnCount, double y) {
		for (int column = 0; column < visibleColumnCount; column++) {
			PropType propType = getPropTypeAt(lane, column);
			if (propType != null) {
				drawProp(graphics, propSprites.get(propType), column * TILE_SIZE, y);
			}
		}
	}

	private void drawLaneObjects(GraphicsContext graphics, int lane, LaneType laneType, int visibleColumnCount, double y) {
		if (laneType == LaneType.ROAD) {
			drawCarObjects(graphics, lane, visibleColumnCount, y);
			return;
		}

		if (laneType == LaneType.TRACK) {
			drawTrainObjects(graphics, lane, visibleColumnCount, y);
			return;
		}

		if (laneType == LaneType.CONSTRUCTION) {
			drawConstructionObjects(graphics, lane, visibleColumnCount, y);
			return;
		}

		for (int column = 0; column < visibleColumnCount; column++) {
			Random cellRandom = createCellRandom(lane, column);
			double x = column * TILE_SIZE;
			if (laneType == LaneType.GRASSLAND && shouldGenerateTree(lane, column)) {
				cellRandom.nextDouble();
				CroppedSprite treeSprite = treeSprites[cellRandom.nextInt(treeSprites.length)];
				double offsetX = (cellRandom.nextDouble() - 0.5) * TILE_SIZE * 0.18;
				double offsetY = (cellRandom.nextDouble() - 0.5) * TILE_SIZE * 0.12;
				drawTree(graphics, treeSprite, x + offsetX, y + offsetY);
			}
		}
	}

	private void drawCarObjects(GraphicsContext graphics, int lane, int visibleColumnCount, double y) {
		RoadTrafficState roadTraffic = getRoadTrafficState(lane);
		double drawY = y + (TILE_SIZE - RoadTrafficState.CAR_HEIGHT) / 2;
		for (MovingVehicle car : roadTraffic.cars) {
			drawMovingSprite(graphics, car.sprite, car.x, drawY, RoadTrafficState.CAR_WIDTH, RoadTrafficState.CAR_HEIGHT, roadTraffic.direction == TrafficDirection.RIGHT);
		}
	}

	private void drawTrainObjects(GraphicsContext graphics, int lane, int visibleColumnCount, double y) {
		TrackTrafficState trackTraffic = getTrackTrafficState(lane);
		for (MovingTrain train : trackTraffic.trains) {
			drawTrainCover(graphics, train.x, y, train.direction == TrafficDirection.RIGHT);
		}
	}

	private void drawConstructionObjects(GraphicsContext graphics, int lane, int visibleColumnCount, double y) {
		for (int column = 0; column < visibleColumnCount; column++) {
			if (shouldGenerateElectricGridAnchor(lane, column)) {
				drawConstructionObstacle(
						graphics,
						ConstructionObstacleType.ELECTRIC_GRID,
						column * TILE_SIZE,
						y,
						TILE_SIZE * 2,
						TILE_SIZE * 2);
			}
		}

		for (int column = 0; column < visibleColumnCount; column++) {
			if (!shouldGenerateDirtPile(lane, column)) {
				continue;
			}

			Random dirtRandom = createConstructionDirtRandom(lane, column);
			dirtRandom.nextDouble();
			double offsetX = (dirtRandom.nextDouble() - 0.5) * TILE_SIZE * 0.14;
			double offsetY = (dirtRandom.nextDouble() - 0.5) * TILE_SIZE * 0.10;
			drawConstructionObstacle(
					graphics,
					ConstructionObstacleType.DIRT_PILE,
					column * TILE_SIZE + offsetX,
					y + offsetY,
					TILE_SIZE,
					TILE_SIZE);
		}
	}

	private void drawTrainCover(GraphicsContext graphics, double x, double y, boolean movingRight) {
		double sourceX = 0;
		double sourceY = trainImage.getHeight() * TrackTrafficState.TRAIN_SOURCE_TOP_RATIO;
		double sourceWidth = trainImage.getWidth();
		double sourceHeight = trainImage.getHeight() * TrackTrafficState.TRAIN_SOURCE_HEIGHT_RATIO;
		double drawY = y + (TILE_SIZE - TrackTrafficState.TRAIN_HEIGHT) / 2;
		if (movingRight) {
			graphics.save();
			graphics.translate(x + TrackTrafficState.TRAIN_WIDTH, drawY);
			graphics.scale(-1, 1);
			graphics.drawImage(trainImage, sourceX, sourceY, sourceWidth, sourceHeight, 0, 0, TrackTrafficState.TRAIN_WIDTH, TrackTrafficState.TRAIN_HEIGHT);
			graphics.restore();
		} else {
			graphics.drawImage(trainImage, sourceX, sourceY, sourceWidth, sourceHeight, x, drawY, TrackTrafficState.TRAIN_WIDTH, TrackTrafficState.TRAIN_HEIGHT);
		}
	}

	private RoadTrafficState getRoadTrafficState(int lane) {
		RoadTrafficState roadTrafficState = roadTrafficStates.get(lane);
		if (roadTrafficState == null) {
			roadTrafficState = new RoadTrafficState(lane, mapSeed, getWidth(), carSprites);
			roadTrafficStates.put(lane, roadTrafficState);
		}
		return roadTrafficState;
	}

	private TrackTrafficState getTrackTrafficState(int lane) {
		TrackTrafficState trackTrafficState = trackTrafficStates.get(lane);
		if (trackTrafficState == null) {
			trackTrafficState = new TrackTrafficState(lane, mapSeed);
			trackTrafficStates.put(lane, trackTrafficState);
		}
		return trackTrafficState;
	}

	// --- 格子随机种子（mapSeed 混合 lane/column 保证可复现） ---

	private Random createCellRandom(int lane, int column) {
		long laneSeed = lane * 0x9E3779B97F4A7C15L;
		long columnSeed = column * 0xBF58476D1CE4E5B9L;
		return new Random(mapSeed ^ laneSeed ^ columnSeed);
	}

	private Random createElectricGridRandom(int lane, int column) {
		long laneSeed = lane * 0x9E3779B97F4A7C15L;
		long columnSeed = column * 0xBF58476D1CE4E5B9L;
		return new Random(mapSeed ^ laneSeed ^ columnSeed ^ 0x83A2E9F1C6D4B507L);
	}

	private Random createConstructionDirtRandom(int lane, int column) {
		long laneSeed = lane * 0x9E3779B97F4A7C15L;
		long columnSeed = column * 0xBF58476D1CE4E5B9L;
		return new Random(mapSeed ^ laneSeed ^ columnSeed ^ 0x4F1BBCDCBFA54019L);
	}

	private void drawCentered(GraphicsContext graphics, Image image, double x, double y, double width, double height) {
		double drawX = x + (TILE_SIZE - width) / 2;
		double drawY = y + (TILE_SIZE - height) / 2;
		graphics.drawImage(image, drawX, drawY, width, height);
	}

	private void drawMovingSprite(GraphicsContext graphics, CroppedSprite sprite, double x, double y, double width, double height, boolean movingRight) {
		double targetWidth = sprite.targetWidth(width);
		double targetHeight = sprite.targetHeight(height);
		double targetY = sprite.targetOffsetY(height);
		if (movingRight) {
			graphics.save();
			graphics.translate(x + width, y);
			graphics.scale(-1, 1);
			graphics.drawImage(
					sprite.image,
					sprite.sourceX,
					sprite.sourceY,
					sprite.sourceWidth,
					sprite.sourceHeight,
					sprite.targetOffsetX(width),
					targetY,
					targetWidth,
					targetHeight);
			graphics.restore();
		} else {
			graphics.drawImage(
					sprite.image,
					sprite.sourceX,
					sprite.sourceY,
					sprite.sourceWidth,
					sprite.sourceHeight,
					sprite.targetX(x, width, false),
					y + targetY,
					targetWidth,
					targetHeight);
		}
	}

	private void drawProp(GraphicsContext graphics, CroppedSprite propSprite, double x, double y) {
		double aspectRatio = propSprite.aspectRatio();
		double drawWidth = aspectRatio >= 1 ? PROP_MAX_SIZE : PROP_MAX_SIZE * aspectRatio;
		double drawHeight = aspectRatio >= 1 ? PROP_MAX_SIZE / aspectRatio : PROP_MAX_SIZE;
		double drawX = x + (TILE_SIZE - drawWidth) / 2;
		double drawY = y + (TILE_SIZE - drawHeight) / 2;
		graphics.drawImage(
				propSprite.image,
				propSprite.sourceX,
				propSprite.sourceY,
				propSprite.sourceWidth,
				propSprite.sourceHeight,
				drawX,
				drawY,
				drawWidth,
				drawHeight);
	}

	private void drawTree(GraphicsContext graphics, CroppedSprite treeSprite, double x, double y) {
		double drawHeight = TREE_HEIGHT;
		double drawWidth = drawHeight * treeSprite.aspectRatio();
		double drawX = x + (TILE_SIZE - drawWidth) / 2;
		double drawY = y + TILE_SIZE - drawHeight;
		graphics.drawImage(
				treeSprite.image,
				treeSprite.sourceX,
				treeSprite.sourceY,
				treeSprite.sourceWidth,
				treeSprite.sourceHeight,
				drawX,
				drawY,
				drawWidth,
				drawHeight);
	}

	private void drawConstructionObstacle(GraphicsContext graphics, ConstructionObstacleType obstacleType,
			double x, double y, double cellWidth, double cellHeight) {
		CroppedSprite obstacleSprite = constructionObstacleSprites.get(obstacleType);
		double maxWidth = obstacleType == ConstructionObstacleType.ELECTRIC_GRID
				? ELECTRIC_GRID_SIZE
				: DIRT_PILE_MAX_WIDTH;
		double maxHeight = obstacleType == ConstructionObstacleType.ELECTRIC_GRID
				? ELECTRIC_GRID_SIZE
				: DIRT_PILE_MAX_HEIGHT;
		double aspectRatio = obstacleSprite.aspectRatio();
		double drawWidth = maxWidth;
		double drawHeight = drawWidth / aspectRatio;
		if (drawHeight > maxHeight) {
			drawHeight = maxHeight;
			drawWidth = drawHeight * aspectRatio;
		}

		double drawX = x + (cellWidth - drawWidth) / 2;
		double drawY = obstacleType == ConstructionObstacleType.DIRT_PILE
				? y + cellHeight - drawHeight
				: y + (cellHeight - drawHeight) / 2;
		graphics.drawImage(
				obstacleSprite.image,
				obstacleSprite.sourceX,
				obstacleSprite.sourceY,
				obstacleSprite.sourceWidth,
				obstacleSprite.sourceHeight,
				drawX,
				drawY,
				drawWidth,
				drawHeight);
	}

	private Image getLaneImage(LaneType laneType) {
		switch (laneType) {
		case ROAD:
			return roadImage;
		case GRASSLAND:
			return grasslandImage;
		case TRACK:
			return trackImage;
		case CONSTRUCTION:
			return constructionImage;
		default:
			return grasslandImage;
		}
	}

}
