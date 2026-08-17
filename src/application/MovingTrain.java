package application;

/** 铁轨上的一列移动列车。 */
final class MovingTrain {
	/** 当前世界坐标 X（像素） */
	double x;
	final TrafficDirection direction;
	/** 横向移动速度（像素/秒） */
	final double speed;
	/** 是否已播放进入画面时的过轨音效 */
	boolean entrySoundPlayed;

	MovingTrain(double x, TrafficDirection direction, double speed) {
		this.x = x;
		this.direction = direction;
		this.speed = speed;
	}
}
