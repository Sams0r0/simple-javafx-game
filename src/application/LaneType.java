package application;

/** 地图车道类型，决定该行的地形、障碍与交通逻辑。 */
enum LaneType {
	/** 公路：有横向行驶的汽车 */
	ROAD,
	/** 草地：可生成树木等静态障碍 */
	GRASSLAND,
	/** 铁轨：周期性出现列车 */
	TRACK,
	/** 施工区：电网、土堆等致命/阻挡障碍 */
	CONSTRUCTION
}
