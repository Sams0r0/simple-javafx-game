package application;

import java.util.Random;

/**
 * 可拾取道具类型。{@code weight} 决定随机生成时的权重；
 * 神秘盒会从 {@link #RANDOM_EFFECTS} 中再随机一种效果。
 */
enum PropType {
	/** 金币：+1 分 */
	COIN(42),
	/** 神秘盒：随机触发其他道具效果 */
	MYSTERY_BOX(14),
	/** 时钟：加速或大幅减速全图交通 */
	CLOCK(12),
	/** 星星：短时无敌 */
	STAR(10),
	/** 纸袋：短时反向操控 */
	PAPER_BAG(8),
	/** 螺旋桨：短时飞行（可越过静态障碍且无敌） */
	PROPELLER(8);

	/** 所有道具权重之和，用于加权随机 */
	static final int TOTAL_WEIGHT = calculateTotalWeight();
	/** 神秘盒可能抽出的效果池（不含神秘盒自身） */
	private static final PropType[] RANDOM_EFFECTS = {
			COIN,
			CLOCK,
			STAR,
			PAPER_BAG,
			PROPELLER
	};

	final int weight;

	PropType(int weight) {
		this.weight = weight;
	}

	private static int calculateTotalWeight() {
		int totalWeight = 0;
		for (PropType propType : values()) {
			totalWeight += propType.weight;
		}
		return totalWeight;
	}

	static PropType randomEffect(Random random) {
		return RANDOM_EFFECTS[random.nextInt(RANDOM_EFFECTS.length)];
	}
}
