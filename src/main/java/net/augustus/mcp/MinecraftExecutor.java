package net.augustus.mcp;

import com.google.common.util.concurrent.ListenableFuture;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import net.minecraft.client.Minecraft;

/** Serializes every access to the mutable Setting tree onto the MC client thread. */
public final class MinecraftExecutor {
   private MinecraftExecutor() {
   }

   @SuppressWarnings("unchecked")
   public static <T> T call(Callable<T> task, long timeoutMs) {
      Minecraft minecraft = Minecraft.getMinecraft();
      if (minecraft == null) {
         throw new McpException("CLIENT_NOT_RUNNING", "Minecraft client is not initialized");
      }
      if (minecraft.isCallingFromMinecraftThread()) {
         try {
            return task.call();
         } catch (McpException e) {
            throw e;
         } catch (Exception e) {
            throw new McpException("INTERNAL_ERROR", "Main-thread task failed", e);
         }
      }

      ListenableFuture future = minecraft.addScheduledTask(task);
      try {
         return (T)future.get(timeoutMs, TimeUnit.MILLISECONDS);
      } catch (TimeoutException e) {
         throw new McpException("MAIN_THREAD_TIMEOUT", "Minecraft main thread did not respond in time");
      } catch (InterruptedException e) {
         Thread.currentThread().interrupt();
         throw new McpException("INTERRUPTED", "Bridge request was interrupted", e);
      } catch (ExecutionException e) {
         Throwable cause = e.getCause();
         if (cause instanceof McpException) {
            throw (McpException)cause;
         }
         throw new McpException("INTERNAL_ERROR", cause == null ? "Main-thread task failed" : cause.getMessage(), cause);
      }
   }
}
