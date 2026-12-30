package org.xhtmlrenderer.swing;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.xhtmlrenderer.resource.ImageResource;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static java.awt.image.BufferedImage.TYPE_INT_ARGB;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ImageResourceLoaderTest {
    @Test
    void cachesIndependentAspectPreservingSizesWithoutMutatingBase(@TempDir Path tempDir) throws Exception {
        BufferedImage source = new BufferedImage(200, 100, TYPE_INT_ARGB);
        Path imageFile = tempDir.resolve("source.png");
        ImageIO.write(source, "png", imageFile.toFile());
        String uri = imageFile.toUri().toString();
        ImageResourceLoader loader = new ImageResourceLoader();

        assertEquals(100, new ImageResourceLoader().get(uri, -1, 50).getImage().getWidth());
        ImageResource base = loader.get(uri);
        ImageResource byHeight = loader.get(uri, -1, 50);
        ImageResource byWidth = loader.get(uri, 50, -1);

        assertEquals(200, base.getImage().getWidth());
        assertEquals(100, base.getImage().getHeight());
        assertEquals(100, byHeight.getImage().getWidth());
        assertEquals(50, byHeight.getImage().getHeight());
        assertEquals(50, byWidth.getImage().getWidth());
        assertEquals(25, byWidth.getImage().getHeight());
        assertSame(byHeight, loader.get(uri, -1, 50));
        assertSame(byWidth, loader.get(uri, 50, -1));
    }

    @Test
    void workerCachesOriginalAndRequestedSize(@TempDir Path tempDir) throws Exception {
        Path file = tempDir.resolve("worker.png");
        ImageIO.write(new BufferedImage(200, 100, TYPE_INT_ARGB), "png", file.toFile());
        String uri = file.toUri().toString();
        var loader = new ImageResourceLoader();
        var queue = new ImageLoadQueue();
        var worker = new ImageLoadWorker(queue);
        var ready = new CountDownLatch(1);
        var target = new MutableFSImage(layout -> ready.countDown());
        worker.start();
        try {
            queue.addToQueue(loader, uri, target, -1, 50);
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            assertEquals(100, target.getWidth());
            assertEquals(50, target.getHeight());
            java.nio.file.Files.delete(file);
            assertEquals(200, loader.get(uri).getImage().getWidth());
            assertSame(target.getImage(), ((AWTFSImage) loader.get(uri, -1, 50).getImage()).getImage());
        } finally {
            worker.interrupt();
            worker.join(5000);
        }
    }
}
