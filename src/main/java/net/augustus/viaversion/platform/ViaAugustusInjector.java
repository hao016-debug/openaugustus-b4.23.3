package net.augustus.viaversion.platform;

import com.viaversion.vialoader.impl.viaversion.VLInjector;

public final class ViaAugustusInjector extends VLInjector {
   @Override
   public String getDecoderName() {
      return "via-decoder";
   }

   @Override
   public String getEncoderName() {
      return "via-encoder";
   }
}
