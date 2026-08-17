package application;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

/**
 * 无限地图的车道类型生成器。
 * 将地图按固定大小的「组」划分，每组内随机排列道路/草地/铁轨，
 * 并保证连续 3 格施工区不会覆盖起始安全区。
 */
final class LaneGenerator {
	/** 起始安全区最上方车道索引 */
	static final int STARTING_AREA_TOP_LANE = -3;
	/** 起始安全区最下方车道索引（玩家出生行） */
	static final int STARTING_AREA_BOTTOM_LANE = 0;

	private static final int ROAD_PER_GROUP = 4;
	private static final int GRASSLAND_PER_GROUP = 3;
	private static final int TRACK_PER_GROUP = 2;
	private static final int CONSTRUCTION_PER_GROUP = 3;
	private static final int NON_CONSTRUCTION_GROUP_SIZE = ROAD_PER_GROUP + GRASSLAND_PER_GROUP + TRACK_PER_GROUP;
	/** 每组车道总数（含施工区） */
	private static final int GROUP_SIZE = NON_CONSTRUCTION_GROUP_SIZE + CONSTRUCTION_PER_GROUP;

	/** 已生成的车道类型缓存，保证同一 laneIndex 结果稳定 */
	private final Map<Integer, LaneType> laneCache = new HashMap<>();
	/** 地图随机种子，决定各组排列 */
	private long mapSeed;

	LaneGenerator(long mapSeed) {
		reset(mapSeed);
	}

	void reset(long mapSeed) {
		this.mapSeed = mapSeed;
		laneCache.clear();
	}

	LaneType getLaneType(int laneIndex) {
		LaneType laneType = laneCache.get(laneIndex);
		if (laneType == null) {
			laneType = generateLaneType(laneIndex);
			laneCache.put(laneIndex, laneType);
		}
		return laneType;
	}

	boolean isStartingAreaLane(int laneIndex) {
		return laneIndex >= STARTING_AREA_TOP_LANE && laneIndex <= STARTING_AREA_BOTTOM_LANE;
	}

	private LaneType generateLaneType(int laneIndex) {
		if (isStartingAreaLane(laneIndex)) {
			return LaneType.GRASSLAND;
		}

		int groupIndex = Math.floorDiv(laneIndex, GROUP_SIZE);
		int indexInGroup = Math.floorMod(laneIndex, GROUP_SIZE);
		LaneType[] group = createShuffledGroup(groupIndex);
		return group[indexInGroup];
	}

	private LaneType[] createShuffledGroup(int groupIndex) {
		LaneType[] group = new LaneType[GROUP_SIZE];
		Random groupRandom = new Random(mapSeed ^ groupIndex * 0x9E3779B97F4A7C15L);
		int constructionStart = chooseConstructionStart(groupIndex, groupRandom);
		for (int i = 0; i < CONSTRUCTION_PER_GROUP; i++) {
			group[constructionStart + i] = LaneType.CONSTRUCTION;
		}

		LaneType[] nonConstructionLanes = createNonConstructionLanes();
		shuffleLaneTypes(nonConstructionLanes, groupRandom);
		int nextNonConstructionLane = 0;
		for (int i = 0; i < group.length; i++) {
			if (group[i] == null) {
				group[i] = nonConstructionLanes[nextNonConstructionLane++];
			}
		}
		return group;
	}

	private int chooseConstructionStart(int groupIndex, Random random) {
		int[] candidateStarts = new int[GROUP_SIZE - CONSTRUCTION_PER_GROUP + 1];
		int candidateCount = 0;
		int firstLaneInGroup = groupIndex * GROUP_SIZE;
		for (int start = 0; start <= GROUP_SIZE - CONSTRUCTION_PER_GROUP; start++) {
			if (!constructionRunTouchesStartingArea(firstLaneInGroup, start)) {
				candidateStarts[candidateCount++] = start;
			}
		}

		if (candidateCount == 0) {
			return random.nextInt(GROUP_SIZE - CONSTRUCTION_PER_GROUP + 1);
		}
		return candidateStarts[random.nextInt(candidateCount)];
	}

	private boolean constructionRunTouchesStartingArea(int firstLaneInGroup, int constructionStart) {
		for (int offset = 0; offset < CONSTRUCTION_PER_GROUP; offset++) {
			if (isStartingAreaLane(firstLaneInGroup + constructionStart + offset)) {
				return true;
			}
		}
		return false;
	}

	private LaneType[] createNonConstructionLanes() {
		LaneType[] lanes = new LaneType[NON_CONSTRUCTION_GROUP_SIZE];
		int nextLane = 0;
		for (int i = 0; i < ROAD_PER_GROUP; i++) {
			lanes[nextLane++] = LaneType.ROAD;
		}
		for (int i = 0; i < GRASSLAND_PER_GROUP; i++) {
			lanes[nextLane++] = LaneType.GRASSLAND;
		}
		for (int i = 0; i < TRACK_PER_GROUP; i++) {
			lanes[nextLane++] = LaneType.TRACK;
		}
		return lanes;
	}

	private void shuffleLaneTypes(LaneType[] lanes, Random random) {
		for (int i = lanes.length - 1; i > 0; i--) {
			int j = random.nextInt(i + 1);
			LaneType temp = lanes[i];
			lanes[i] = lanes[j];
			lanes[j] = temp;
		}
	}
}
