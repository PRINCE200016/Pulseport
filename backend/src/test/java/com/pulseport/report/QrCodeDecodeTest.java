package com.pulseport.report;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.client.j2se.BufferedImageLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Every generated QR PNG must decode back to its content, whatever the random branch token.
 * PURE_BARCODE and TRY_HARDER are the decoder hints for clean, generated images; without them
 * ZXing's finder-pattern search occasionally misses a perfectly valid synthetic code.
 */
public class QrCodeDecodeTest {

    public static final Map<DecodeHintType, Object> HINTS = Map.of(DecodeHintType.PURE_BARCODE, Boolean.TRUE,
            DecodeHintType.TRY_HARDER, Boolean.TRUE);

    @Test
    void randomJoinLinksAlwaysDecode() throws Exception {
        QrCodeService service = new QrCodeService(new PdfFonts());
        SecureRandom random = new SecureRandom();
        for (int i = 0; i < 200; i++) {
            byte[] token = new byte[32];
            random.nextBytes(token);
            String url = "https://pulseport.example/join/" + HexFormat.of().formatHex(token);
            var image = ImageIO.read(new ByteArrayInputStream(service.png(url, QrCodeService.DEFAULT_PNG_SIZE)));
            String decoded = new MultiFormatReader()
                    .decode(new BinaryBitmap(new HybridBinarizer(new BufferedImageLuminanceSource(image))), HINTS).getText();
            assertThat(decoded).as("QR %d", i).isEqualTo(url);
        }
    }
}
