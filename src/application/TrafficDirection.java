package application;

/** 车辆/列车在车道上的横向移动方向。 */
enum TrafficDirection {
	LEFT(-1),
	RIGHT(1);

	/** 每帧位置增量符号（-1 向左，+1 向右） */
	final int sign;

	TrafficDirection(int sign) {
		this.sign = sign;
	}
}
