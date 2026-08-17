package application;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

/**
 * 安全路径生成器：从玩家起始列出发，向前（负 lane 方向）逐行生成
 * 一条每步最多横向偏移 1 格的「安全走廊」。该走廊内的格子不生成
 * 树木、土堆等静态障碍，保证地图理论上始终可通行。
 */
final class SafePathGenerator {
	/** 相邻两行安全路径列索引的最大差值 */
	private static final int MAX_COLUMN_STEP = 1;
	private static final long RANDOM_SALT = 0x6A09E667F3BCC909L;

	/** lane -> 该行的安全路径中心列 */
	private final Map<Integer, Integer> safePathColumns = new HashMap<>();
	private int columnCount = -1;
	private int startColumn = -1;
	private int furthestLane = LaneGenerator.STARTING_AREA_BOTTOM_LANE;
	private long mapSeed;

	void reset() {
		safePathColumns.clear();
		columnCount = -1;
		startColumn = -1;
		furthestLane = LaneGenerator.STARTING_AREA_BOTTOM_LANE;
	}

	/**
	 * 判断指定格子是否落在安全走廊内（含与下一行的插值带）。
	 * 走廊宽度为相邻两行路径列之间的 min~max 区间。
	 */
	boolean isSafeRouteCell(int lane, int column, int currentColumnCount, int currentStartColumn, long currentMapSeed) {
		if (column < 0 || column >= currentColumnCount) {
			return false;
		}

		ensureCache(currentColumnCount, currentStartColumn, currentMapSeed);
		int currentPathColumn = getSafePathColumn(lane);
		int nextPathColumn = getSafePathColumn(lane - 1);
		int leftColumn = Math.min(currentPathColumn, nextPathColumn);
		int rightColumn = Math.max(currentPathColumn, nextPathColumn);
		return column >= leftColumn && column <= rightColumn;
	}

	private int getSafePathColumn(int lane) {
		if (lane >= LaneGenerator.STARTING_AREA_BOTTOM_LANE) {
			return startColumn;
		}

		while (furthestLane > lane) {
			int currentLane = furthestLane;
			int currentColumn = safePathColumns.getOrDefault(currentLane, startColumn);
			int nextLane = currentLane - 1;
			int nextColumn = chooseSafePathColumn(nextLane, currentColumn);
			safePathColumns.put(nextLane, nextColumn);
			furthestLane = nextLane;
		}
		return safePathColumns.getOrDefault(lane, startColumn);
	}

	private void ensureCache(int currentColumnCount, int currentStartColumn, long currentMapSeed) {
		int normalizedColumnCount = Math.max(1, currentColumnCount);
		int normalizedStartColumn = clampColumn(currentStartColumn, normalizedColumnCount);
		if (columnCount == normalizedColumnCount
				&& startColumn == normalizedStartColumn
				&& mapSeed == currentMapSeed
				&& safePathColumns.containsKey(LaneGenerator.STARTING_AREA_BOTTOM_LANE)) {
			return;
		}

		safePathColumns.clear();
		columnCount = normalizedColumnCount;
		startColumn = normalizedStartColumn;
		mapSeed = currentMapSeed;
		furthestLane = LaneGenerator.STARTING_AREA_BOTTOM_LANE;
		safePathColumns.put(LaneGenerator.STARTING_AREA_BOTTOM_LANE, startColumn);
	}

	private int chooseSafePathColumn(int lane, int previousColumn) {
		if (columnCount <= 1 || isStartingAreaLane(lane)) {
			return startColumn;
		}

		Random random = createSafePathRandom(lane);
		int delta = random.nextInt(MAX_COLUMN_STEP * 2 + 1) - MAX_COLUMN_STEP;
		int column = previousColumn + delta;
		if (column < 0 || column >= columnCount) {
			column = previousColumn - delta;
		}
		return clampColumn(column, columnCount);
	}

	private boolean isStartingAreaLane(int lane) {
		return lane >= LaneGenerator.STARTING_AREA_TOP_LANE
				&& lane <= LaneGenerator.STARTING_AREA_BOTTOM_LANE;
	}

	private Random createSafePathRandom(int lane) {
		long laneSeed = lane * 0x9E3779B97F4A7C15L;
		return new Random(mapSeed ^ laneSeed ^ RANDOM_SALT);
	}

	private int clampColumn(int column, int totalColumns) {
		return Math.max(0, Math.min(column, totalColumns - 1));
	}
}
