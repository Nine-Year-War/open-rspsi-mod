package rspsi.gui;

import rspsi.Main;

import javax.swing.*;
import java.io.File;
import java.io.IOException;

public class WindowManager extends JFrame {
    private static boolean refreshButtonClicked = false;

    public static boolean isRefreshButtonClicked() {
        return refreshButtonClicked;
    }

    public static void setRefreshButtonClicked(boolean clicked) {
        refreshButtonClicked = clicked;
    }
}
