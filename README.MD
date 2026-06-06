# Webcam Capture for ImageJ
該專案為 ImageJ 提供了一個插件，讓您可以使用 OpenCV 擷取網路攝影機影片。該插件旨在與最新版本的 ImageJ 和 OpenCV 配合使用，並提供一個簡單的介面來選擇相機索引和顯示視訊來源。

## =Installation=
- 安裝 ImageJ 軟體。您可以從官網下載ImageJ：[https://imagej.net/Fiji/Downloads](https://imagej.net/Fiji/Downloads)。 

- 安裝 Java 開發工具包 (JDK) 17 或更高版本。您可以從 Oracle 官網下載 JDK：[https://www.oracle.com/java/technologies/javase-jdk17-downloads.html](https://www.oracle.com/java/technologies/javase-jdk17-downloads.html)。

- 安裝 OpenCV Java 函式庫。您可以從官方 OpenCV 網站下載 OpenCV Java 函式庫：[https://opencv.org/releases/](https://opencv.org/releases/)。請確保下載與您的作業系統和架構相符的版本。

- 建立 E2D_webcam_plugin 目錄到 ImageJ 的 plugins 目錄下。將 E2D_webcam_plugin.java 檔案複製到 E2D_webcam_plugin 目錄中，通常位於 ImageJ 安裝目錄下的 plugins 資料夾。


## 安裝與配置 64 位元樹莓派的 OpenCV Java 環境

### 第一步：安裝與配置 64 位元樹莓派的 OpenCV Java 環境
    - 在樹莓派 Linux 系統上，我們直接透過 apt 取得與核心完美貼合的 64 位元 OpenCV Java 函式庫，這可以完全避開自己編譯原始碼的痛苦：
    安裝 Linux 內建的 OpenCV Java 核心與 C++ 庫：
    ```bash
    sudo apt update
    sudo apt install libopencv-java
    ```
   
### 第二步：確認 OpenCV Java 綁定已安裝
    - 安裝完成後，請確認 OpenCV Java 綁定已經成功安裝在 系統中。你可以在 /usr/share/java/ 目錄下找到 opencv-4xx.jar，這就是 OpenCV 的 Java 綁定庫。同時，對應的 native library（libopencv_java4xx.so）會自動安裝在 /usr/lib/jni/ 目錄下。
    
    ```bash
    cd ~/.imagej/plugins/E2D_webcam_plugin #切換到你的插件目錄
    ls /usr/share/java/opencv*.jar  #如果你看到了這些文件，恭喜你，OpenCV Java 綁定已經成功安裝了！
    cp /usr/share/java/opencv.jar ./opencv.jar #將 opencv.jar 複製到當前目錄，方便後續編譯使用
    ```

### 第三步：手動編譯你的 ImageJ 插件
現在我們要用 JDK 17 將新代碼編譯成 .class 字節碼。編譯時需要載入 ImageJ 的核心 ij.jar 以及剛才複製過來的 opencv.jar：

    ```bash
    cd ~/.imagej/plugins/E2D_webcam_plugin #切換到你的插件目錄
    javac -cp ".:/usr/share/java/ij.jar:./opencv.jar" E2D_webcam_plugin.java
    ```
編譯完成後，你會在目錄下看到嶄新的 E2D_webcam_plugin.class 檔案。

### 第四步：引導 Native Library 路徑並啟動 ImageJ

請使用以下命令來啟動你的 ImageJ：

```bash
    cd ~/.imagej/plugins/   #切換到你的插件目錄
java -Djava.library.path=/usr/lib/jni -jar /usr/share/java/ij.jar 
(提示：你可以把這一行長指令寫入你平常啟動 ImageJ 的快捷桌面啟動檔或 .bashrc 別名中。)
```
啟動後，在 ImageJ 的 Plugins 選單中點擊打開此插件，此時選單會變成讓我們選擇 Camera Index。你可以測試選擇 0、2 或 4。這樣一來，你的 UNIQUESKY_CAR_CAMERA 就能繞過舊的 BridJ，直接透過 OpenCV 流暢地把影像餵進 ImageJ 了！

### 安裝與配置 64 位元Windows的 OpenCV Java 環境

### 第一步：安裝與配置 64 位元 Windows 的 OpenCV Java 環境
    - 在 Windows 系統上，我們可以直接從 OpenCV 官方網站下載適用於 Windows 的 64 位元 OpenCV Java 函式庫，這樣就不需要自己編譯原始碼了：
    下載並安裝適用於 Windows 的 OpenCV Java 函式庫：
    - 前往 OpenCV 官方網站：[https://opencv.org/releases/](https://opencv.org/releases/)。
    - 下載適用於 Windows 的最新版本的 OpenCV（例如 opencv-4.x.x-vc14_vc15.exe）。
    - 安裝完成後，找到安裝目錄下的 opencv/build/java/ 目錄，裡面會有 opencv-4xx.jar 和對應的 native library（例如 opencv_java4xx.dll）。
### 第二步：確認 OpenCV Java 綁定已安裝
    - 安裝完成後，請確認 OpenCV Java 綁定已經成功安裝在系統中。你可以在安裝目錄下的 opencv/build/java/ 目錄中找到 opencv-4xx.jar，這就是 OpenCV 的 Java 綁定庫。同時，對應的 native library（例如 opencv_java4xx.dll）會自動安裝在同一目錄下。
    
    ```cmd
    dir C:\path\to\opencv\build\java\opencv-4xx.jar
    dir C:\path\to\opencv\build\java\opencv_java4xx.dll #如果你看到了這些文件，恭喜你，OpenCV Java 綁定已經成功安裝了！   
    cp C:\path\to\opencv\build\java\opencv-4xx.jar .\opencv.jar #將 opencv-4xx.jar 複製到當前目錄，方便後續編譯使用
    cp C:\path\to\opencv\build\java\opencv_java4xx.dll .\opencv.dll #將 opencv_java4xx.dll 複製到當前目錄，方便後續啟動使用
    ```
### 第三步：手動編譯你的 ImageJ 插件
將新代碼編譯成 .class 字節碼。編譯時需要載入 ImageJ 的核心 ij.jar 以及剛才複製過來的 opencv.jar：
--release 8 是為了確保編譯出來的 .class 文件能在 Java 8 環境下運行，因為 ImageJ 目前仍然基於 Java 8 開發。

    ```cmd
    cd C:\path\to\your\ImageJ\plugins\E2D_webcam_plugin #切換到你的插件目錄
    javac.exe --release 8 -cp ".;..\..\ij.jar;.\opencv.jar" E2D_webcam_plugin.java
    ```
編譯完成後，你會在目錄下看到嶄新的 E2D_webcam_plugin.class 檔案。

### 第四步：引導 Native Library 路徑並啟動 ImageJ
這是最關鍵的一步。因為 OpenCV 的底層底驅動是 C++ 動態庫（opencv_java4xx.dll），Java 虛擬機啟動時必須知道它躺在哪裡（我們剛才複製到當前目錄了）。
請使用以下命令來啟動你的 ImageJ：

```cmd
cd C:\path\to\your\ImageJ\plugins\   #切換到你的插件目錄
java -Djava.library.path=. -jar C:\path\to\your\ImageJ\ij.jar
(提示：你可以把這一行長指令寫入你平常啟動 ImageJ 的快捷桌面啟動檔或環境變數中。)
```
啟動後，在 ImageJ 的 Plugins 選單中點擊打開此插件 

