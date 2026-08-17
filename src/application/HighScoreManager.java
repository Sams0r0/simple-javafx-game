package application;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** 最高分读写：优先使用用户目录下的持久化文件，并兼容旧版项目根目录文件。 */
final class HighScoreManager {
	/** 新版最高分存储路径（~/.crossyroad/highscore.txt） */
	private static final Path SCORE_FILE = Path.of(System.getProperty("user.home"), ".crossyroad", "highscore.txt");
	/** 旧版最高分文件（项目根目录） */
	private static final Path LEGACY_SCORE_FILE = Path.of("highscores.txt");

	int loadHighScore() {
		int highScore = Math.max(readHighScore(SCORE_FILE), readHighScore(LEGACY_SCORE_FILE));
		if (highScore > 0 && !Files.exists(SCORE_FILE)) {
			saveHighScore(highScore);
		}
		return highScore;
	}

	void saveHighScore(int highScore) {
		Path parent = SCORE_FILE.getParent();
		try {
			if (parent != null) {
				Files.createDirectories(parent);
			}
		} catch (IOException exception) {
			System.out.println("Could not create high score directory.");
			return;
		}

		try {
			Files.writeString(SCORE_FILE, Integer.toString(Math.max(0, highScore)) + System.lineSeparator());
		} catch (IOException exception) {
			System.out.println("Could not save high score.");
		}
	}

	private int readHighScore(Path scoreFile) {
		if (!Files.exists(scoreFile)) {
			return 0;
		}

		int loadedHighScore = 0;
		try (BufferedReader reader = Files.newBufferedReader(scoreFile)) {
			String line;
			while ((line = reader.readLine()) != null) {
				if (!line.isBlank()) {
					loadedHighScore = Math.max(loadedHighScore, Integer.parseInt(line.trim()));
				}
			}
		} catch (Exception exception) {
			return 0;
		}
		return loadedHighScore;
	}
}
