package application;

/** 玩家移动方向，包含列（左右）与行（前后/上下车道）的网格偏移。 */
enum MoveDirection {
	UP(0, -1),
	DOWN(0, 1),
	LEFT(-1, 0),
	RIGHT(1, 0);

	/** 列方向偏移（-1 左，+1 右） */
	final int columnDelta;
	/** 车道方向偏移（-1 向前，+1 向后） */
	final int laneDelta;

	MoveDirection(int columnDelta, int laneDelta) {
		this.columnDelta = columnDelta;
		this.laneDelta = laneDelta;
	}

	/** 返回相反方向，用于「纸袋」道具导致的反向操控。 */
	MoveDirection opposite() {
		switch (this) {
		case UP:
			return DOWN;
		case DOWN:
			return UP;
		case LEFT:
			return RIGHT;
		case RIGHT:
			return LEFT;
		default:
			return this;
		}
	}
}
