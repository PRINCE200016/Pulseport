package com.pulseport.gym;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.client.j2se.BufferedImageLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.pulseport.auth.User;
import com.pulseport.security.Role;
import com.pulseport.support.IntegrationTestSupport;
import com.pulseport.support.TenantFixture;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;

import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** M2.1 branch QR and poster: content, scope (owner: gym; branch admin: own branch) and roles. */
class ManageBranchQrIntegrationTest extends IntegrationTestSupport {

    private static final String QR = "/api/v1/manage/branches/{id}/qr";
    private static final String POSTER = "/api/v1/manage/branches/{id}/qr-poster";

    @Value("${app.public-base-url}")
    private String publicBaseUrl;

    private TenantFixture fx;
    private Branch branch;

    @BeforeEach
    void setUp() {
        fx = createTenantFixture();
        branch = fx.gymA().branch1().branch();
        branch.setBranchCode("TQ" + branch.getId() + "-B01");
        branch.setName("Kothrud (कोथरूड)");
        branchRepository.save(branch);
    }

    private MockHttpServletResponse download(String path, Long id, User user) throws Exception {
        return mockMvc.perform(get(path, id).header("Authorization", bearer(accessTokenFor(user))))
                .andReturn().getResponse();
    }

    @Test
    @DisplayName("the PNG encodes the branch's fixed join link")
    void qrEncodesJoinLink() throws Exception {
        MockHttpServletResponse response = download(QR, branch.getId(), fx.gymA().owner());

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(response.getContentType()).isEqualTo(MediaType.IMAGE_PNG_VALUE);
        assertThat(response.getHeader("Content-Disposition")).contains("pulseport-" + branch.getBranchCode().toLowerCase() + "-qr.png");
        var image = ImageIO.read(new ByteArrayInputStream(response.getContentAsByteArray()));
        String decoded = new MultiFormatReader().decode(new BinaryBitmap(new HybridBinarizer(
                new BufferedImageLuminanceSource(image))), com.pulseport.report.QrCodeDecodeTest.HINTS).getText();
        String base = publicBaseUrl.endsWith("/") ? publicBaseUrl.substring(0, publicBaseUrl.length() - 1) : publicBaseUrl;
        assertThat(decoded).isEqualTo(base + "/join/" + branch.getMemberQrToken());
    }

    @Test
    @DisplayName("the poster names gym and branch, has bilingual instructions and embeds only the Noto fonts")
    void posterContent() throws Exception {
        MockHttpServletResponse response = download(POSTER, branch.getId(), fx.gymA().branch1().admin());

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(response.getContentType()).isEqualTo(MediaType.APPLICATION_PDF_VALUE);
        try (PDDocument pdf = Loader.loadPDF(response.getContentAsByteArray())) {
            String text = new PDFTextStripper().getText(pdf);
            assertThat(text).contains("Scan to join", fx.gymA().gym().getName(), "Kothrud", "Open your phone camera",
                    "Fill the form and wait for approval");
            List<String> fonts = new ArrayList<>();
            for (var name : pdf.getPage(0).getResources().getFontNames()) {
                PDFont font = pdf.getPage(0).getResources().getFont(name);
                fonts.add(font.getName());
                assertThat(font.isEmbedded()).as(font.getName() + " embedded").isTrue();
            }
            assertThat(fonts).allMatch(f -> f.contains("NotoSans"));
            assertThat(fonts).anyMatch(f -> f.contains("Devanagari"));

            Path preview = Path.of("target", "poster-preview", "branch-poster.png");
            Files.createDirectories(preview.getParent());
            ImageIO.write(new PDFRenderer(pdf).renderImageWithDPI(0, 110), "PNG", preview.toFile());
        }
    }

    @Test
    @DisplayName("a Branch Admin gets only their own branch; other branches and gyms are 404")
    void branchAdminScope() throws Exception {
        User admin = fx.gymA().branch1().admin();
        assertThat(download(QR, branch.getId(), admin).getStatus()).isEqualTo(200);
        assertThat(download(QR, fx.gymA().branch2().branch().getId(), admin).getStatus()).isEqualTo(404);
        assertThat(download(POSTER, fx.gymA().branch2().branch().getId(), admin).getStatus()).isEqualTo(404);
        assertThat(download(QR, fx.gymB().branch1().branch().getId(), admin).getStatus()).isEqualTo(404);

        // The owner sees every branch of the gym, but not another gym's
        assertThat(download(QR, fx.gymA().branch2().branch().getId(), fx.gymA().owner()).getStatus()).isEqualTo(200);
        assertThat(download(POSTER, fx.gymB().branch1().branch().getId(), fx.gymA().owner()).getStatus()).isEqualTo(404);
        assertThat(download(QR, Long.MAX_VALUE, fx.gymA().owner()).getStatus()).isEqualTo(404);
    }

    @Test
    @DisplayName("members and the Platform Admin cannot download branch QR codes")
    void roles() throws Exception {
        for (User user : List.of(fx.gymA().branch1().members().get(0), createUser(Role.PLATFORM_ADMIN, null, null, "ACTIVE", null))) {
            mockMvc.perform(get(QR, branch.getId()).header("Authorization", bearer(accessTokenFor(user))))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.errorCode").value("FORBIDDEN"));
        }
        mockMvc.perform(get(QR, branch.getId())).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("the admin of a deactivated branch is locked out of /manage as well")
    void inactiveBranchAdmin() throws Exception {
        String adminToken = accessTokenFor(fx.gymA().branch1().admin());
        branch.setStatus(BranchStatus.INACTIVE);
        branchRepository.save(branch);
        accountStateCache.evictBranch(branch.getId());

        mockMvc.perform(get(QR, branch.getId()).header("Authorization", bearer(adminToken)))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist("Content-Disposition"))
                .andExpect(jsonPath("$.errorCode").value("BRANCH_INACTIVE"));
    }
}
