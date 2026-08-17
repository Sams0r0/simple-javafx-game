package application;

/**
 * 难度等级：随分数（或前进距离）提升，影响障碍密度、道具概率与车速。
 */
enum DifficultyLevel {
	EASY(1, "EASY", 0, 1.0, 1.0, 1.0),
	BUSY(2, "BUSY", 20, 1.14, 0.80, 1.12),
	HARD(3, "HARD", 50, 1.35, 0.60, 1.28),
	MAX(4, "MAX", 100, 1.62, 0.42, 1.48);

	private final int levelNumber;
	private final String displayName;
	/** 达到该难度所需的最低分数 */
	private final int minimumScore;
	/** 障碍生成概率倍率（越大越难） */
	private final double obstacleMultiplier;
	/** 道具生成概率倍率 */
	private final double propMultiplier;
	/** 公路车速倍率 */
	private final double roadSpeedMultiplier;

	DifficultyLevel(int levelNumber, String displayName, int minimumScore,
			double obstacleMultiplier, double propMultiplier, double roadSpeedMultiplier) {
		this.levelNumber = levelNumber;
		this.displayName = displayName;
		this.minimumScore = minimumScore;
		this.obstacleMultiplier = obstacleMultiplier;
		this.propMultiplier = propMultiplier;
		this.roadSpeedMultiplier = roadSpeedMultiplier;
	}

	/** 根据当前分数返回对应难度（取满足条件的最高档）。 */
	static DifficultyLevel forScore(int score) {
		DifficultyLevel result = EASY;
		for (DifficultyLevel difficultyLevel : values()) {
			if (score >= difficultyLevel.minimumScore) {
				result = difficultyLevel;
			}
		}
		return result;
	}

	int getLevelNumber() {
		return levelNumber;
	}

	String getDisplayName() {
		return displayName;
	}

	String getStyleClass() {
		return "difficulty-level-" + levelNumber;
	}

	double getRoadSpeedMultiplier() {
		return roadSpeedMultiplier;
	}

	double adjustObstacleChance(double baseChance, double maxChance) {
		return Math.min(maxChance, baseChance * obstacleMultiplier);
	}

	double adjustPropChance(double baseChance) {
		return baseChance * propMultiplier;
	}
}
