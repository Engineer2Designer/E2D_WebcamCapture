import ij.IJ;
import ij.ImagePlus;
import ij.ImageStack;
import ij.Macro;
import ij.Prefs;
import ij.WindowManager;
import ij.gui.GenericDialog;
import ij.gui.ImageRoi;
import ij.macro.Interpreter;
import ij.measure.Calibration;
import ij.plugin.PlugIn;
import ij.process.ColorProcessor;
import ij.process.FHT;
import ij.process.ImageProcessor;
import ij.process.ImageStatistics;

import java.awt.Color;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferByte;
import java.util.Calendar;

// 引入 OpenCV 核心組件
import org.opencv.core.Core;
import org.opencv.core.Mat;
import org.opencv.videoio.VideoCapture;
import org.opencv.videoio.Videoio;

/**
 * 跨平台修正版 ImageJ Webcam 插件 (使用 OpenCV 驅動)
 * 同時相容 樹莓派 5 (Linux V4L2) 與 Windows (DirectShow) 環境
 * 具備智慧型相對路徑解析，免去寫死絕對路徑與系統環境變數干擾的困擾
 */
public class E2D_webcam_plugin implements PlugIn {

static {
		try {
			String os = System.getProperty("os.name").toLowerCase();
			if (os.contains("win")) {
				String currentDir = System.getProperty("user.dir");
				java.io.File dllFile = null;

				// 🚀 智慧型路徑自動修正：防範 plugins\plugins 重複疊加
				if (currentDir.endsWith("plugins") || currentDir.endsWith("plugins\\")) {
					// 如果目前工作目錄已經在 plugins 了，就直接接子目錄
					dllFile = new java.io.File(currentDir + "\\E2D_WebcamCapture", "opencv.dll");
				} else if (currentDir.endsWith("E2D_WebcamCapture") || currentDir.endsWith("E2D_WebcamCapture\\")) {
					// 如果已經在 E2D_WebcamCapture 目錄內
					dllFile = new java.io.File(currentDir, "opencv.dll");
				} else {
					// 如果是在 ImageJ 主目錄下
					dllFile = new java.io.File(currentDir + "\\plugins\\E2D_WebcamCapture", "opencv.dll");
				}

				// 檢查最終計算出的路徑是否真的有這個檔案
				if (dllFile.exists()) {
					System.load(dllFile.getAbsolutePath());
					IJ.log("【成功】已精準定位並強制載入 opencv 驅動： " + dllFile.getAbsolutePath());
				} else {
					// 如果上面的智慧判斷還是找不到（防呆），直接盲測目前的相對路徑
					java.io.File fallback = new java.io.File("E2D_WebcamCapture\\opencv.dll");
					if (fallback.exists()) {
						System.load(fallback.getAbsolutePath());
						IJ.log("【成功】通過相對路徑盲測載入驅動： " + fallback.getAbsolutePath());
					} else {
						// 萬一還是失敗，丟給下方的 catch 做全域盲尋
						throw new java.io.FileNotFoundException("找不到 opencv.dll，預期路徑為: " + dllFile.getAbsolutePath());
					}
				}
			} else {
				// Linux / 樹莓派環境
				System.loadLibrary(Core.NATIVE_LIBRARY_NAME);
			}
		} catch (Throwable e) {
			IJ.log("【系統提示】智慧路徑載入失敗：" + e.getMessage() + "。嘗試全域盲尋...");
			try {
				System.loadLibrary(Core.NATIVE_LIBRARY_NAME);
			} catch (UnsatisfiedLinkError e2) {
				try {
					System.loadLibrary("opencv_java");
				} catch (UnsatisfiedLinkError e3) {
					IJ.log("【核心錯誤】無法載入 OpenCV 原生動態庫，請檢查 opencv.dll 是否放在 E2D_WebcamCapture 目錄內。");
				}
			}
		}
	}

	VideoCapture camera;
	Mat frameMat;
	BufferedImage image;
	ImagePlus imp, imp2, fft, outputImage;
	ImageProcessor ip;
	int camID = 0, width = 0, height = 0, interval = 1, nFrames = 1;
	float calib = 1;
	String unit = "pixel";
	private String macro;
	boolean grab = false, customSize = false, doTimelapse = false, shiftToStart = false, doFFT = false, doMacro = false;
	boolean displayFPS = true;
	private FHT fht;

	private GenericDialog gd;

	public void run(String s) {

		// 讀取暫存的使用者相機設定
		camID = (int) Prefs.get("Webcam.camID", 0);
		customSize = (boolean) Prefs.get("Webcam.customSize", false);
		width = (int) Prefs.get("Webcam.width", 640);
		height = (int) Prefs.get("Webcam.height", 480);

		if (!showDialog())
			return;

		// 自動偵測作業系統並切換後端驅動
		String os = System.getProperty("os.name").toLowerCase();
		if (os.contains("win")) {
			// Windows 環境：強制作動 DirectShow 後端 (CAP_DSHOW = 700)
			camera = new VideoCapture(camID, Videoio.CAP_DSHOW);
		} else {
			// Linux/樹莓派環境：維持原本的 V4L2 後端 (CAP_V4L2 = 1200)
			camera = new VideoCapture(camID, Videoio.CAP_V4L2);
		}

		if (!camera.isOpened()) {
			IJ.log("【錯誤】無法打開 OpenCV 相機，Device Index: " + camID + " (OS: " + os + ")");
			return;
		}

		Prefs.set("Cam.newImage", false);

		// 設定自訂解析度 (如果使用者有勾選)
		if (customSize && (width > 0) && (height > 0)) {
			camera.set(Videoio.CAP_PROP_FRAME_WIDTH, width);
			camera.set(Videoio.CAP_PROP_FRAME_HEIGHT, height);
		}

		// 獲取相機硬體最終決定啟用的真實寬高
		int actualWidth = (int) camera.get(Videoio.CAP_PROP_FRAME_WIDTH);
		int actualHeight = (int) camera.get(Videoio.CAP_PROP_FRAME_HEIGHT);
		if (actualWidth <= 0 || actualHeight <= 0) {
			actualWidth = (width > 0) ? width : 640;
			actualHeight = (height > 0) ? height : 480;
		}

		frameMat = new Mat();
		ip = new ColorProcessor(actualWidth, actualHeight);
		imp = new ImagePlus("", ip);
		imp2 = new ImagePlus("tmp");

		Calibration cal = imp.getCalibration();
		cal.setUnit(unit);
		cal.pixelWidth = calib;
		cal.pixelHeight = calib;

		WindowManager.addWindow(imp.getWindow());
		imp.show();

		long frames = 0;
		double frameRate;
		long currentTime, initialTime = Calendar.getInstance().getTimeInMillis(), diff, frameTime;
		frameTime = initialTime;
		String framerateString;
		frameTime = Calendar.getInstance().getTimeInMillis();
		String times = "<timestamps>";
		boolean timelapseFired = false;

		// 串流主迴圈
		while (!(IJ.escapePressed() || null == imp.getWindow())) {

			// OpenCV 抓取影格
			if (camera.read(frameMat) && !frameMat.empty()) {
				// 將 OpenCV Mat 矩陣快速轉換為 BufferedImage 供 ImageJ 顯示
				image = matToBufferedImage(frameMat);

				if (doFFT) {
					imp2.setImage(image);
					ip = imp2.getProcessor();
					fht = new FHT(pad(ip));
					fht.setShowProgress(false);
					fht.transform();
					ImageProcessor ps = fht.getPowerSpectrum();
					imp.setProcessor(ps);
					imp.updateAndDraw();
					int size = imp.getWidth() / 4;
					ImageRoi roi = new ImageRoi(0, 0, ip.resize(size, size * ip.getHeight() / ip.getWidth()));
					imp.setOverlay(roi, Color.BLACK, 1, Color.BLACK);

				} else {
					imp2.setImage(image);
					ip = imp2.getProcessor();
					if (imp.getNSlices() > 1) {
						imp.getImageStack().setProcessor(ip, imp.getNSlices());
						imp.setStack("Live (press Escape to finish, Space to add one frame)", imp.getImageStack());
					} else {
						if (doMacro) {
							if(IJ.escapePressed()) break;
							if (runMacro(macro, imp2))
								ip = imp2.getProcessor();
								imp2.saveRoi();
						}
						imp.setProcessor(ip);
						if (doMacro) imp.restoreRoi();
						imp.updateAndDraw();
					}

					if (displayFPS) {
						frames++;
						currentTime = Calendar.getInstance().getTimeInMillis();
						diff = currentTime - initialTime;
						if (diff > 0) {
							frameRate = (double) frames * 1000;
							frameRate /= diff;
						} else
							frameRate = 0;
						framerateString = String.format("%.1f fps", frameRate);
						IJ.showStatus(framerateString);
					}
					imp.updateAndDraw();

					Prefs.set("Cam.newImage", true);

					if ((IJ.shiftKeyDown() && doTimelapse) || (!shiftToStart))
						timelapseFired = true;

					if (grab)
						break;

					if (IJ.spaceBarDown()
							|| (doTimelapse && timelapseFired && (frameTime + interval - Calendar.getInstance()
									.getTimeInMillis()) < 0) && (imp.getNSlices() < nFrames)) {
						ImageStack imageStack = imp.getImageStack();
						imageStack.addSlice("", new ColorProcessor(image));
						frameTime = Calendar.getInstance().getTimeInMillis();
						imp.setStack("Live (press Escape to finish, Space to add one frame)", imageStack);
						imp.setSlice(imp.getNSlices());
						times += "\n" + frameTime;

						imageStack = null;
						IJ.setKeyUp(KeyEvent.VK_SPACE);
						if (imp.getNSlices() == nFrames)
							grab = true;
					}
				}
			}
		}

		imp.setTitle("Snap");

		if (doFFT) {
			imp.setProcessor(ip);
			imp.setOverlay(null);
			IJ.run(imp, "FFT", "");
			IJ.run("Tile");
		}
		frameTime = Calendar.getInstance().getTimeInMillis();
		times += "\n" + frameTime;

		imp.setProperty("Info", times + "\n</timestamps>");

		// 釋放 OpenCV 相機與暫存矩陣
		camera.release();
		frameMat.release();

		Prefs.set("Webcam.camID", camID);
		Prefs.set("Webcam.width", actualWidth);
		Prefs.set("Webcam.height", actualHeight);
		Prefs.set("Webcam.interval", interval);
		Prefs.set("Webcam.nFrames", nFrames);
		Prefs.set("Webcam.doTimelapse", doTimelapse);
		Prefs.set("Webcam.shiftToStart", shiftToStart);
		Prefs.set("Webcam.displayFPS", displayFPS);
		Prefs.set("Webcam.customSize", customSize);
		Prefs.set("Webcam.doMacro", doMacro);
		Prefs.set("Webcam.macro", macro);

		cal = imp.getCalibration();

		if ((cal.pixelWidth != calib) || (cal.getUnit() != unit)) {
			if (IJ.showMessageWithCancel("Preferences", "Calibration changed, replace?")) {
				Prefs.set("Webcam.calib", cal.pixelWidth);
				Prefs.set("Webcam.calUnit", cal.getUnit());
			}
		} else {
			Prefs.set("Webcam.calib", calib);
			Prefs.set("Webcam.calUnit", unit);
		}
	}

	boolean showDialog() {
		String[] cameraIndexes = {"0", "1", "2", "3", "4", "5", "6"};
		String defaultChoice = String.valueOf(camID);

		customSize = (boolean) Prefs.get("Webcam.customSize", false);
		width = (int) Prefs.get("Webcam.width", width);
		height = (int) Prefs.get("Webcam.height", height);
		calib = (float) Prefs.get("Webcam.calib", 1.0);
		unit = (String) Prefs.get("Webcam.calUnit", "\u00B5m");
		macro = (String) Prefs.get("Webcam.macro", "run('8-bit Color', 'number=4');");
		displayFPS = (boolean) Prefs.get("Webcam.displayFPS", displayFPS);
		shiftToStart = (boolean) Prefs.get("Webcam.shiftToStart", false);
		doTimelapse = (boolean) Prefs.get("Webcam.doTimelapse", false);
		doFFT = (boolean) Prefs.get("Webcam.doFFT", false);
		doMacro = (boolean) Prefs.get("Webcam.doMacro", false);
		interval = (int) Prefs.get("Webcam.interval", interval);
		nFrames = (int) Prefs.get("Webcam.nFrames", nFrames);

		gd = new GenericDialog("IJ OpenCV webcam plugin...");
		gd.addChoice("Camera Index (ID)", cameraIndexes, defaultChoice);
		gd.addCheckbox("Show FPS in status bar", displayFPS);
		gd.addCheckbox("Grab and return", false);
		gd.addCheckbox("Custom size", customSize);
		gd.addNumericField("Width", width, 0, 5, "pixels");
		gd.addNumericField("Height", height, 0, 5, "pixels");
		gd.addMessage("\nCalibration");
		gd.addStringField("Unit", unit);
		gd.addNumericField("Pixel_size", calib, 8, 12, "units/px");
		gd.addMessage("\nTimelapse");

		gd.addCheckbox("Do timelapse", doTimelapse);
		gd.addCheckbox("Press_Shift to start", shiftToStart);

		gd.addNumericField("Interval", interval, 0, 6, "msecs");
		gd.addNumericField("Frames", nFrames, 0, 6, "");
		gd.addCheckbox("Live FFT instead of image", doFFT);
		gd.addCheckbox("Process Live Image", doMacro);
		gd.addTextAreas(macro, null, 5, 40);

		gd.showDialog();
		if (gd.wasCanceled())
			return false;

		camID = Integer.parseInt(gd.getNextChoice());
		displayFPS = gd.getNextBoolean();
		grab = (boolean) gd.getNextBoolean();
		customSize = (boolean) gd.getNextBoolean();
		width = (int) gd.getNextNumber();
		height = (int) gd.getNextNumber();
		unit = (String) gd.getNextString();
		calib = (float) gd.getNextNumber();
		doTimelapse = gd.getNextBoolean();
		shiftToStart = gd.getNextBoolean();
		interval = (int) gd.getNextNumber();
		nFrames = (int) gd.getNextNumber();
		doFFT = gd.getNextBoolean();
		doMacro = gd.getNextBoolean();
		macro = gd.getTextArea1().getText();
		return true;
	}

	ImageProcessor pad(ImageProcessor ip) {
		int originalWidth = ip.getWidth();
		int originalHeight = ip.getHeight();
		int maxN = Math.max(originalWidth, originalHeight);
		int i = 2;
		while (i < maxN)
			i *= 2;
		if (i == maxN && originalWidth == originalHeight) {
			return ip;
		}
		maxN = i;
		ImageStatistics stats = ImageStatistics.getStatistics(ip, ImageStatistics.MEAN, null);
		ImageProcessor ip2 = ip.createProcessor(maxN, maxN);
		ip2.setValue(stats.mean);
		ip2.fill();
		ip2.insert(ip, 0, 0);
		return ip2;
	}

	private boolean runMacro(String macro, ImagePlus imp) {
		WindowManager.setTempCurrentImage(imp);
		Interpreter interp = new Interpreter();
		try {
			outputImage = interp.runBatchMacro(macro, imp);
		} catch(Throwable e) {
			interp.abortMacro();
			String msg = e.getMessage();
			if (!(e instanceof RuntimeException && msg!=null && e.getMessage().equals(Macro.MACRO_CANCELED)))
				IJ.handleException(e);
			return false;
		} finally {
			WindowManager.setTempCurrentImage(null);
		}
		return true;
	}

	/**
	 * 高效轉換工具：將 OpenCV 的 BGR 影格矩陣直接複製給 Java BufferedImage
	 */
	private BufferedImage matToBufferedImage(Mat mat) {
		int width = mat.cols();
		int height = mat.rows();
		int channels = mat.channels();
		byte[] sourcePixels = new byte[width * height * channels];
		mat.get(0, 0, sourcePixels);

		BufferedImage image;
		if (channels == 1) {
			image = new BufferedImage(width, height, BufferedImage.TYPE_BYTE_GRAY);
		} else {
			image = new BufferedImage(width, height, BufferedImage.TYPE_3BYTE_BGR);
		}

		final byte[] targetPixels = ((DataBufferByte) image.getRaster().getDataBuffer()).getData();
		System.arraycopy(sourcePixels, 0, targetPixels, 0, sourcePixels.length);
		return image;
	}
}