package application;

/** 公路上的一辆移动汽车。 */
final class MovingVehicle {
	/** 当前世界坐标 X（像素） */
	double x;
	/** 车辆精灵图（已裁剪透明边） */
	final CroppedSprite sprite;

	MovingVehicle(double x, CroppedSprite sprite) {
		this.x = x;
		this.sprite = sprite;
	}
}
