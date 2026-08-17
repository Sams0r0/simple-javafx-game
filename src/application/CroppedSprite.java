package application;

import javafx.scene.image.Image;
import javafx.scene.image.PixelReader;

/**
 * 精灵图裁剪工具：自动去除 PNG 透明边距，并计算绘制时的目标尺寸与偏移。
 * 用于车辆、树木、道具等素材在网格内的居中显示。
 */
final class CroppedSprite {
	/** 判定为「可见像素」的最低不透明度 */
	private static final double SPRITE_OPACITY_THRESHOLD = 0.04;
	/** 裁剪时在边界外保留的像素边距 */
	private static final int SPRITE_CROP_PADDING_PIXELS = 2;

	final Image image;
	final double sourceX;
	final double sourceY;
	final double sourceWidth;
	final double sourceHeight;

	private CroppedSprite(Image image, double sourceX, double sourceY, double sourceWidth, double sourceHeight) {
		this.image = image;
		this.sourceX = sourceX;
		this.sourceY = sourceY;
		this.sourceWidth = sourceWidth;
		this.sourceHeight = sourceHeight;
	}

	/** 从整张图片中扫描非透明区域并生成裁剪后的精灵。 */
	static CroppedSprite fromVisiblePixels(Image image) {
		PixelReader pixelReader = image.getPixelReader();
		if (pixelReader == null) {
			return new CroppedSprite(image, 0, 0, image.getWidth(), image.getHeight());
		}

		int width = (int) image.getWidth();
		int height = (int) image.getHeight();
		int minX = width;
		int minY = height;
		int maxX = -1;
		int maxY = -1;

		for (int y = 0; y < height; y++) {
			for (int x = 0; x < width; x++) {
				if (pixelReader.getColor(x, y).getOpacity() > SPRITE_OPACITY_THRESHOLD) {
					minX = Math.min(minX, x);
					minY = Math.min(minY, y);
					maxX = Math.max(maxX, x);
					maxY = Math.max(maxY, y);
				}
			}
		}

		if (maxX < minX || maxY < minY) {
			return new CroppedSprite(image, 0, 0, image.getWidth(), image.getHeight());
		}

		double sourceX = Math.max(0, minX - SPRITE_CROP_PADDING_PIXELS);
		double sourceY = Math.max(0, minY - SPRITE_CROP_PADDING_PIXELS);
		double sourceWidth = Math.min(width, maxX + SPRITE_CROP_PADDING_PIXELS + 1) - sourceX;
		double sourceHeight = Math.min(height, maxY + SPRITE_CROP_PADDING_PIXELS + 1) - sourceY;
		return new CroppedSprite(image, sourceX, sourceY, sourceWidth, sourceHeight);
	}

	double aspectRatio() {
		return sourceWidth / sourceHeight;
	}

	double targetOffsetX(double fullWidth) {
		return fullWidth * sourceX / image.getWidth();
	}

	double targetOffsetY(double fullHeight) {
		return fullHeight * sourceY / image.getHeight();
	}

	double targetX(double fullX, double fullWidth, boolean mirrored) {
		if (mirrored) {
			return fullX + fullWidth - targetOffsetX(fullWidth) - targetWidth(fullWidth);
		}
		return fullX + targetOffsetX(fullWidth);
	}

	double targetY(double fullY, double fullHeight) {
		return fullY + targetOffsetY(fullHeight);
	}

	double targetWidth(double fullWidth) {
		return fullWidth * sourceWidth / image.getWidth();
	}

	double targetHeight(double fullHeight) {
		return fullHeight * sourceHeight / image.getHeight();
	}
}
