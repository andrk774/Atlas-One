package ru.paket;

import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

/** Run the same file, editor and class navigation flows on both supported platform endpoints. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk={26,36})
@GraphicsMode(GraphicsMode.Mode.LEGACY)
public class ViewerVersionsTest extends ViewerTest {}
