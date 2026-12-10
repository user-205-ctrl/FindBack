package com.findback.ui;

import com.findback.exception.AuthException;
import com.findback.exception.ItemException;

import javax.swing.SwingWorker;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/** 页面拥有一个任务槽，旧查询和已销毁页面的回调不会更新界面。 */
final class ItemWorker {
    private static final Logger LOGGER = Logger.getLogger(ItemWorker.class.getName());
    private SwingWorker<?, ?> current;

    boolean busy() {
        return current != null;
    }

    <T> void start(Callable<T> task, Consumer<T> success, Consumer<String> failure) {
        cancel();
        current = new SwingWorker<T, Void>() {
            @Override
            protected T doInBackground() throws Exception {
                return task.call();
            }

            @Override
            protected void done() {
                if (current != this) {
                    return;
                }
                current = null;
                try {
                    success.accept(get());
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    failure.accept("操作已中断，请重试。");
                } catch (ExecutionException exception) {
                    Throwable cause = exception.getCause();
                    if (cause instanceof ItemException || cause instanceof AuthException) {
                        failure.accept(cause.getMessage());
                    } else if (cause instanceof java.io.IOException) {
                        failure.accept("文件读写失败，请检查保存位置、权限及文件是否被占用。");
                    } else {
                        LOGGER.log(Level.WARNING, "读写物品记录失败", cause);
                        failure.accept("暂时无法完成操作，请稍后重试。");
                    }
                }
            }
        };
        current.execute();
    }

    void cancel() {
        SwingWorker<?, ?> previous = current;
        current = null;
        if (previous != null) {
            previous.cancel(true);
        }
    }
}
