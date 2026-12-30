package org.xhtmlrenderer.swing;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.xhtmlrenderer.resource.ImageResource;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;

import static java.awt.image.BufferedImage.TYPE_INT_ARGB;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.xhtmlrenderer.swing.ImageResourceLoader.NO_OP_REPAINT_LISTENER;

class ImageResourceLoaderTest {
    @Test
    void cachesIndependentAspectPreservingSizesWithoutMutatingBase(@TempDir Path tempDir) throws Exception {
        BufferedImage source = new BufferedImage(200, 100, TYPE_INT_ARGB);
        Path imageFile = tempDir.resolve("source.png");
        ImageIO.write(source, "png", imageFile.toFile());
        String uri = imageFile.toUri().toString();
        ImageResourceLoader loader = new ImageResourceLoader();

        assertThat(new ImageResourceLoader().get(uri, -1, 50).getImage().getWidth()).isEqualTo(100);
        ImageResource base = loader.get(uri);
        ImageResource byHeight = loader.get(uri, -1, 50);
        ImageResource byWidth = loader.get(uri, 50, -1);

        assertThat(base.getImage().getWidth()).isEqualTo(200);
        assertThat(base.getImage().getHeight()).isEqualTo(100);
        assertThat(byHeight.getImage().getWidth()).isEqualTo(100);
        assertThat(byHeight.getImage().getHeight()).isEqualTo(50);
        assertThat(byWidth.getImage().getWidth()).isEqualTo(50);
        assertThat(byWidth.getImage().getHeight()).isEqualTo(25);
        assertThat(loader.get(uri, -1, 50)).isSameAs(byHeight);
        assertThat(loader.get(uri, 50, -1)).isSameAs(byWidth);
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
            assertThat(ready.await(5, SECONDS)).isTrue();
            assertThat(target.getWidth()).isEqualTo(100);
            assertThat(target.getHeight()).isEqualTo(50);
            Files.delete(file);
            assertThat(loader.get(uri).getImage().getWidth()).isEqualTo(200);
            assertThat(((AWTFSImage) loader.get(uri, -1, 50).getImage()).getImage()).isSameAs(target.getImage());
        } finally {
            worker.interrupt();
            worker.join(5000);
        }
    }

    @Test
    void queuesRequestedSizeWhileOriginalIsStillLoading() throws Exception {
        String uri = "https://example.com/image.png";
        var queue = new ImageLoadQueue();
        var loader = new ImageResourceLoader(16, NO_OP_REPAINT_LISTENER, queue);

        ImageResource original = loader.get(uri);
        ImageResource byHeight = loader.get(uri, -1, 50);

        assertThat(byHeight.isLoaded()).isFalse();
        assertThat(byHeight.getImage()).isNotSameAs(original.getImage());
        assertThat(loader.get(uri, -1, 50)).isSameAs(byHeight);
        assertThat(queue.size()).isEqualTo(2);
        ImageLoadItem item = queue.getTask();
        assertThat(item._mfsImage).isSameAs(byHeight.getImage());
        assertThat(item._targetWidth).isEqualTo(-1);
        assertThat(item._targetHeight).isEqualTo(50);
    }

    @Test
    void acceptsZeroDimensionWhileOriginalIsStillLoading() {
        String uri = "https://example.com/image.png";
        var loader = new ImageResourceLoader(16, NO_OP_REPAINT_LISTENER, new ImageLoadQueue());

        assertThat(loader.get(uri).isLoaded()).isFalse();
        assertThat(loader.get(uri, 0, 50).isLoaded()).isFalse();
    }
}
