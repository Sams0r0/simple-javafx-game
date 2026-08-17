package application;

import java.net.URL;
import java.util.function.IntConsumer;

import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.event.ActionEvent;
import javafx.scene.effect.DropShadow;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Background;
import javafx.scene.layout.BackgroundFill;
import javafx.scene.layout.CornerRadii;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.stage.Stage;

/**
 * 游戏启动器：负责主菜单、设置、暂停、教程等 UI 层，
 * 以及游戏开始/结束时的状态切换与最高分持久化。
 */
public class GameLauncher {
	/** 右上角分数徽章的宽度（像素） */
	private static final double SCORE_BADGE_WIDTH = 292;
	/** 右上角分数徽章的高度（像素） */
	private static final double SCORE_BADGE_HEIGHT = 99;

	private final HighScoreManager highScoreManager = new HighScoreManager();
	private StackPane rootStack;
	private InfiniteMapPane gamePane;
	private VBox mainMenuUI;
	private VBox settingsUI;
	private VBox pauseMenu;
	private StackPane scoreOverlay;
	private StackPane tutorialOverlay;
	private Text scoreOverlayText;
	private CheckBox scoreHudToggle;
	private int highScore;
	private boolean gameActive;
	/** 是否显示游戏内 HUD 分数徽章 */
	private boolean scoreHudEnabled = true;

	/** 初始化场景、菜单与游戏面板，并显示主窗口。 */
	public void start(Stage primaryStage) {
		highScore = highScoreManager.loadHighScore();

		rootStack = new StackPane();
		gamePane = new InfiniteMapPane();
		gamePane.setScoreLabelVisible(false);
		gamePane.setDifficultyLabelVisible(false);
		gamePane.setPaused(true);
		gamePane.setOnGameOver(new IntConsumer() {
			@Override
			public void accept(int finishedScore) {
				recordFinishedScore(finishedScore);
			}
		});
		gamePane.setOnReturnToMenu(new Runnable() {
			@Override
			public void run() {
				returnToMainMenuAfterGameOver();
			}
		});
		gamePane.setOnRestartGame(new Runnable() {
			@Override
			public void run() {
				startGame();
			}
		});
		gamePane.setHighScore(highScore);
		rootStack.getChildren().add(gamePane);

		createMainMenu();
		createSettingsMenu();
		createPauseMenu();
		createInGameScoreOverlay();
		createTutorialOverlay();
		rootStack.getChildren().add(mainMenuUI);

		Scene scene = new Scene(rootStack, 960, 720);
		URL stylesheet = getClass().getResource("application.css");
		if (stylesheet != null) {
			scene.getStylesheets().add(stylesheet.toExternalForm());
		}
		scene.addEventFilter(KeyEvent.KEY_PRESSED, this::handleGlobalKeyPressed);

		primaryStage.setTitle("Crossy Road");
		primaryStage.setMinWidth(640);
		primaryStage.setMinHeight(520);
		primaryStage.setScene(scene);
		primaryStage.show();
		mainMenuUI.requestFocus();
	}

	private void createMainMenu() {
		mainMenuUI = new VBox(20);
		mainMenuUI.setAlignment(Pos.CENTER);
		mainMenuUI.setBackground(new Background(new BackgroundFill(Color.rgb(20, 24, 30, 0.72), CornerRadii.EMPTY, Insets.EMPTY)));

		Text title = new Text("CROSSY ROAD");
		title.setFont(Font.font("Arial", FontWeight.BOLD, 48));
		title.setFill(Color.WHITE);

		Button startBtn = createImageButton("/pictures/btn_start.png", "/pictures/btn_start_hover.png");
		Button settingsBtn = createImageButton("/pictures/btn_settings.png", "/pictures/btn_settings_hover.png");
		Button exitBtn = createImageButton("/pictures/btn_exit.png", "/pictures/btn_exit_hover.png");

		startBtn.setOnAction(event -> startGame());
		settingsBtn.setOnAction(event -> showPanel(settingsUI));
		exitBtn.setOnAction(event -> Platform.exit());

		mainMenuUI.getChildren().addAll(title, startBtn, settingsBtn, exitBtn);
	}

	private void createSettingsMenu() {
		settingsUI = new VBox(24);
		settingsUI.setAlignment(Pos.CENTER);
		settingsUI.setPadding(new Insets(40));
		settingsUI.setBackground(new Background(new BackgroundFill(Color.rgb(25, 30, 38, 0.92), CornerRadii.EMPTY, Insets.EMPTY)));

		Text title = new Text("GAME SETTINGS");
		title.setFont(Font.font("Arial", FontWeight.BOLD, 34));
		title.setFill(Color.WHITE);

		Label hudLabel = new Label("HUD Score");
		hudLabel.setTextFill(Color.WHITE);
		hudLabel.setFont(Font.font("Arial", FontWeight.BOLD, 18));

		scoreHudToggle = new CheckBox();
		scoreHudToggle.setSelected(true);
		scoreHudToggle.addEventFilter(ActionEvent.ACTION, event -> SoundEffects.play(SoundEffects.Sound.BUTTON));
		scoreHudToggle.selectedProperty().addListener((observable, oldValue, selected) -> {
			scoreHudEnabled = selected;
			updateScoreOverlayVisibility();
		});

		HBox hudRow = new HBox(12, hudLabel, scoreHudToggle);
		hudRow.setAlignment(Pos.CENTER);

		Button backBtn = createImageButton("/pictures/btn_back.png", "/pictures/btn_back_hover.png");
		backBtn.setOnAction(event -> showPanel(mainMenuUI));

		settingsUI.getChildren().addAll(title, hudRow, backBtn);
	}

	private void createPauseMenu() {
		pauseMenu = new VBox(20);
		pauseMenu.setAlignment(Pos.CENTER);
		pauseMenu.setBackground(new Background(new BackgroundFill(Color.rgb(0, 0, 0, 0.72), CornerRadii.EMPTY, Insets.EMPTY)));

		Button resumeBtn = createImageButton("/pictures/btn_resume.png", "/pictures/btn_resume_hover.png");
		Button homeBtn = createImageButton("/pictures/btn_back.png", "/pictures/btn_back_hover.png");

		resumeBtn.setOnAction(event -> hidePauseMenu());
		homeBtn.setOnAction(event -> stopGameAndReturn());

		pauseMenu.getChildren().addAll(resumeBtn, homeBtn);
	}

	private void createInGameScoreOverlay() {
		scoreOverlay = new StackPane();
		scoreOverlay.setMinSize(SCORE_BADGE_WIDTH, SCORE_BADGE_HEIGHT);
		scoreOverlay.setPrefSize(SCORE_BADGE_WIDTH, SCORE_BADGE_HEIGHT);
		scoreOverlay.setMaxSize(SCORE_BADGE_WIDTH, SCORE_BADGE_HEIGHT);
		scoreOverlay.setMouseTransparent(true);
		scoreOverlay.setVisible(false);

		ImageView badgeImage = new ImageView(loadImage("/pictures/score_badge.png"));
		badgeImage.setFitWidth(SCORE_BADGE_WIDTH);
		badgeImage.setPreserveRatio(true);

		scoreOverlayText = new Text();
		scoreOverlayText.textProperty().bind(gamePane.scoreProperty().asString("%d"));
		scoreOverlayText.setFont(Font.font("Consolas", FontWeight.BOLD, 31));
		scoreOverlayText.setFill(Color.rgb(255, 247, 178));
		scoreOverlayText.setStroke(Color.rgb(15, 18, 26));
		scoreOverlayText.setStrokeWidth(1.1);
		scoreOverlayText.setEffect(new DropShadow(7, Color.rgb(0, 0, 0, 0.72)));
		StackPane.setAlignment(scoreOverlayText, Pos.CENTER_RIGHT);
		StackPane.setMargin(scoreOverlayText, new Insets(0, 28, 0, 108));

		scoreOverlay.getChildren().addAll(badgeImage, scoreOverlayText);
		StackPane.setAlignment(scoreOverlay, Pos.TOP_RIGHT);
		StackPane.setMargin(scoreOverlay, new Insets(14, 20, 0, 0));
		rootStack.getChildren().add(scoreOverlay);
	}

	private void createTutorialOverlay() {
		tutorialOverlay = new StackPane();
		tutorialOverlay.getStyleClass().add("tutorial-overlay");
		tutorialOverlay.setVisible(false);
		tutorialOverlay.setManaged(false);
		tutorialOverlay.setFocusTraversable(true);
		tutorialOverlay.prefWidthProperty().bind(rootStack.widthProperty());
		tutorialOverlay.prefHeightProperty().bind(rootStack.heightProperty());

		Label title = new Label("HOW TO PLAY");
		title.getStyleClass().add("tutorial-title");

		ImageView movementImage = createTutorialImage("/pictures/tutorial/tutorial_move.png");
		ImageView goalImage = createTutorialImage("/pictures/tutorial/tutorial_goal.png");
		ImageView powerUpsImage = createTutorialImage("/pictures/tutorial/tutorial_powerups.png");

		Button startButton = new Button("Start Run");
		startButton.getStyleClass().add("tutorial-start-button");
		startButton.setFocusTraversable(false);
		startButton.addEventFilter(ActionEvent.ACTION, event -> SoundEffects.play(SoundEffects.Sound.BUTTON));
		startButton.setOnAction(event -> finishTutorialAndResume());

		VBox panel = new VBox(11, title, movementImage, goalImage, powerUpsImage, startButton);
		panel.getStyleClass().add("tutorial-panel");
		panel.setAlignment(Pos.CENTER);
		panel.setMaxWidth(760);
		panel.setMaxHeight(Region.USE_PREF_SIZE);

		tutorialOverlay.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
			if (event.getCode() == KeyCode.ENTER || event.getCode() == KeyCode.SPACE) {
				finishTutorialAndResume();
			}
			event.consume();
		});
		tutorialOverlay.getChildren().add(panel);
		rootStack.getChildren().add(tutorialOverlay);
	}

	private ImageView createTutorialImage(String resourcePath) {
		ImageView imageView = new ImageView(loadImage(resourcePath));
		imageView.getStyleClass().add("tutorial-image");
		imageView.setPreserveRatio(true);
		imageView.setSmooth(true);
		imageView.fitWidthProperty().bind(Bindings.min(680, rootStack.widthProperty().subtract(80)));
		return imageView;
	}

	private Button createImageButton(String normalResourcePath, String hoverResourcePath) {
		Button button = new Button();
		Image normalImg = loadImage(normalResourcePath);
		Image hoverImg = loadImage(hoverResourcePath);
		ImageView imageView = new ImageView(normalImg);
		imageView.setFitWidth(260);
		imageView.setPreserveRatio(true);

		button.setGraphic(imageView);
		button.setStyle("-fx-background-color: transparent; -fx-border-color: transparent; -fx-padding: 0; -fx-cursor: hand;");
		button.setFocusTraversable(false);
		button.addEventFilter(ActionEvent.ACTION, event -> SoundEffects.play(SoundEffects.Sound.BUTTON));
		button.setOnMouseEntered(event -> imageView.setImage(hoverImg));
		button.setOnMouseExited(event -> imageView.setImage(normalImg));
		return button;
	}

	private Image loadImage(String resourcePath) {
		URL url = getClass().getResource(resourcePath);
		if (url == null) {
			throw new IllegalArgumentException("Cannot find UI image: " + resourcePath);
		}
		return new Image(url.toExternalForm());
	}

	private void startGame() {
		rootStack.getChildren().removeAll(mainMenuUI, settingsUI, pauseMenu);
		gameActive = true;
		gamePane.setPaused(true);
		gamePane.restartGame();
		SoundEffects.stopAmbientLoop();
		showTutorialOverlay();
	}

	private void stopGameAndReturn() {
		if (gameActive && !gamePane.isGameOver()) {
			recordFinishedScore(gamePane.getScore());
		}
		gameActive = false;
		hideTutorialOverlay();
		gamePane.setPaused(true);
		SoundEffects.stopAmbientLoop();
		updateScoreOverlayVisibility();
		showPanel(mainMenuUI);
	}

	private void returnToMainMenuAfterGameOver() {
		hideTutorialOverlay();
		gamePane.setPaused(true);
		SoundEffects.stopAmbientLoop();
		gamePane.restartGame();
		showPanel(mainMenuUI);
	}

	private void showPanel(VBox targetPanel) {
		gameActive = false;
		hideTutorialOverlay();
		gamePane.setPaused(true);
		SoundEffects.stopAmbientLoop();
		updateScoreOverlayVisibility();
		rootStack.getChildren().removeAll(mainMenuUI, settingsUI, pauseMenu);
		rootStack.getChildren().add(targetPanel);
		targetPanel.requestFocus();
	}

	private void showPauseMenu() {
		if (isTutorialVisible()) {
			return;
		}
		gamePane.setPaused(true);
		if (!rootStack.getChildren().contains(pauseMenu)) {
			rootStack.getChildren().add(pauseMenu);
		}
		pauseMenu.toFront();
	}

	private void hidePauseMenu() {
		rootStack.getChildren().remove(pauseMenu);
		gamePane.setPaused(false);
		updateScoreOverlayVisibility();
		scoreOverlay.toFront();
		gamePane.requestFocus();
	}

	private void handleGlobalKeyPressed(KeyEvent event) {
		if (isTutorialVisible()) {
			if (event.getCode() == KeyCode.ESCAPE) {
				event.consume();
			}
			return;
		}

		if (event.getCode() != KeyCode.ESCAPE || !gameActive || gamePane.isGameOver()) {
			return;
		}

		if (rootStack.getChildren().contains(pauseMenu)) {
			hidePauseMenu();
		} else {
			showPauseMenu();
		}
		event.consume();
	}

	private void updateScoreOverlayVisibility() {
		if (scoreOverlay != null) {
			scoreOverlay.setVisible(gameActive && scoreHudEnabled && !isTutorialVisible());
		}
		if (gamePane != null) {
			gamePane.setDifficultyLabelVisible(gameActive && !isTutorialVisible());
		}
	}

	private void showTutorialOverlay() {
		tutorialOverlay.setManaged(true);
		tutorialOverlay.setVisible(true);
		tutorialOverlay.toFront();
		updateScoreOverlayVisibility();
		tutorialOverlay.requestFocus();
	}

	private void hideTutorialOverlay() {
		if (tutorialOverlay != null) {
			tutorialOverlay.setVisible(false);
			tutorialOverlay.setManaged(false);
		}
	}

	private boolean isTutorialVisible() {
		return tutorialOverlay != null && tutorialOverlay.isVisible();
	}

	private void finishTutorialAndResume() {
		if (!isTutorialVisible()) {
			return;
		}

		hideTutorialOverlay();
		gamePane.setPaused(false);
		SoundEffects.startAmbientLoop();
		updateScoreOverlayVisibility();
		scoreOverlay.toFront();
		gamePane.requestFocus();
	}

	private void recordFinishedScore(int finishedScore) {
		if (finishedScore > highScore) {
			highScore = finishedScore;
			highScoreManager.saveHighScore(highScore);
		}
		gamePane.setHighScore(highScore);
	}
}
