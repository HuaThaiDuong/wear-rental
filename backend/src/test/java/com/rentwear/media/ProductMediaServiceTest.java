package com.rentwear.media;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

import com.rentwear.audit.AuditAction;
import com.rentwear.audit.AuditService;
import com.rentwear.audit.AuditTarget;
import com.rentwear.common.MediaUrls;
import com.rentwear.media.dto.MediaDto;
import com.rentwear.media.dto.MediaItemRequest;
import com.rentwear.media.dto.SignatureRequest;
import com.rentwear.product.Product;
import com.rentwear.product.ProductMedia;
import com.rentwear.product.ProductMediaRepository;
import com.rentwear.product.ProductMediaType;
import com.rentwear.product.ProductRepository;

class ProductMediaServiceTest {
    private static final Instant NOW = Instant.parse("2026-12-15T03:00:00Z");

    private final ProductRepository productRepository = mock();
    private final ProductMediaRepository mediaRepository = mock();
    private final AuditService audit = mock();
    private final ProductMediaService service = new ProductMediaService(productRepository, mediaRepository, mock(),
            new MediaUrls("http://localhost:8080"), audit, Clock.fixed(NOW, ZoneOffset.UTC));
    private final Product product = new Product();

    @BeforeEach
    void setUp() {
        product.setName("Vest");
        given(productRepository.findById(4L)).willReturn(Optional.of(product));
        given(mediaRepository.saveAll(anyList())).willAnswer(inv -> inv.getArgument(0));
    }

    private static MediaItemRequest image(String url) {
        return new MediaItemRequest("IMAGE", url);
    }

    private static MediaItemRequest video(String url) {
        return new MediaItemRequest("VIDEO", url);
    }

    private void assertRejected(MediaItemRequest... items) {
        assertThatThrownBy(() -> service.replace(4L, Arrays.asList(items)))
                .hasFieldOrPropertyWithValue("code", "VALIDATION_ERROR");
        verify(mediaRepository, never()).deleteByProductIdAndType(any(), any());
        verifyNoInteractions(audit);
    }

    private static ProductMedia stored(String url) {
        ProductMedia m = new ProductMedia();
        m.setUrl(url);
        return m;
    }

    @Test
    @SuppressWarnings("unchecked")
    void replace_imagesFirst_firstImageIsPrimary_ownUrlStoredRelative() {
        List<MediaDto> result = service.replace(4L, List.of(
                video("https://res.test/v.mp4"),
                image("http://localhost:8080/images/products/a.webp"),
                image("https://res.test/b.webp")));

        assertThat(result).containsExactly(
                new MediaDto(null, ProductMediaType.IMAGE, "http://localhost:8080/images/products/a.webp", true, 0),
                new MediaDto(null, ProductMediaType.IMAGE, "https://res.test/b.webp", false, 1),
                new MediaDto(null, ProductMediaType.VIDEO, "https://res.test/v.mp4", false, 0));
        assertThat(product.getUpdatedAt()).isEqualTo(NOW);

        ArgumentCaptor<List<ProductMedia>> saved = ArgumentCaptor.captor();
        InOrder order = inOrder(mediaRepository);
        order.verify(mediaRepository).deleteByProductIdAndType(4L, ProductMediaType.VIDEO);
        order.verify(mediaRepository).flush();
        order.verify(mediaRepository).saveAll(saved.capture());
        assertThat(saved.getValue().getFirst().getUrl()).isEqualTo("/images/products/a.webp");
        verify(audit).log(AuditAction.PRODUCT_MEDIA_CHANGED, AuditTarget.PRODUCT, 4L, "Vest", "Ảnh: 0 → 2; Video: 0 → 1");
    }

    @Test
    void replace_sameMedia_isNotLogged_reorderIs() {
        given(mediaRepository.findByProductIdAndTypeOrderBySortOrderAscIdAsc(4L, ProductMediaType.IMAGE))
                .willReturn(List.of(stored("/images/a.webp"), stored("https://res.test/b.webp")));
        MediaItemRequest a = image("http://localhost:8080/images/a.webp");
        MediaItemRequest b = image("https://res.test/b.webp");

        service.replace(4L, List.of(a, b));
        verifyNoInteractions(audit);

        service.replace(4L, List.of(b, a));
        verify(audit).log(AuditAction.PRODUCT_MEDIA_CHANGED, AuditTarget.PRODUCT, 4L, "Vest", "Ảnh: đã sửa");
    }

    @Test
    void replace_tooMany_isRejected() {
        assertRejected(IntStream.range(0, 9).mapToObj(i -> image("https://res.test/" + i)).toArray(MediaItemRequest[]::new));
        assertRejected(video("https://res.test/1"), video("https://res.test/2"), video("https://res.test/3"));
    }

    @Test
    void replace_duplicateUrl_isRejected() {
        assertRejected(image("https://res.test/a"), image(" https://res.test/a "));
    }

    @Test
    void unknownProduct_isNotFound() {
        assertThatThrownBy(() -> service.replace(99L, List.of())).hasFieldOrPropertyWithValue("code", "NOT_FOUND");
        assertThatThrownBy(() -> service.get(99L)).hasFieldOrPropertyWithValue("code", "NOT_FOUND");
        assertThatThrownBy(() -> service.sign(new SignatureRequest(99L, "image")))
                .hasFieldOrPropertyWithValue("code", "NOT_FOUND");
    }
}
