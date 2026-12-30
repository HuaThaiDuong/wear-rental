package com.rentwear.media;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.rentwear.audit.AuditAction;
import com.rentwear.audit.AuditChanges;
import com.rentwear.audit.AuditService;
import com.rentwear.audit.AuditTarget;
import com.rentwear.common.ApiException;
import com.rentwear.common.MediaUrls;
import com.rentwear.media.dto.MediaDto;
import com.rentwear.media.dto.MediaItemRequest;
import com.rentwear.media.dto.SignatureRequest;
import com.rentwear.media.dto.SignatureResponse;
import com.rentwear.product.Product;
import com.rentwear.product.ProductMedia;
import com.rentwear.product.ProductMediaRepository;
import com.rentwear.product.ProductMediaType;
import com.rentwear.product.ProductRepository;

import lombok.RequiredArgsConstructor;

/** Ảnh và video của sản phẩm (contract iter2 10.1). */
@Service
@RequiredArgsConstructor
public class ProductMediaService {
    static final int MAX_IMAGES = 8;
    static final int MAX_VIDEOS = 2;

    private final ProductRepository productRepository;
    private final ProductMediaRepository productMediaRepository;
    private final CloudinarySigner signer;
    private final MediaUrls mediaUrls;
    private final AuditService audit;
    private final Clock clock;

    @Transactional(readOnly = true)
    public SignatureResponse sign(SignatureRequest req) {
        return signer.sign(findProduct(req.productId()).getId(), req.resourceType());
    }

    @Transactional(readOnly = true)
    public List<MediaDto> get(Long productId) {
        findProduct(productId);
        return Stream.of(ProductMediaType.IMAGE, ProductMediaType.VIDEO)
                .flatMap(type -> productMediaRepository
                        .findByProductIdAndTypeOrderBySortOrderAscIdAsc(productId, type).stream())
                .map(this::toDto).toList();
    }

    /** Thay toàn bộ ảnh và video. Ảnh đầu tiên là ảnh chính. */
    @Transactional
    public List<MediaDto> replace(Long productId, List<MediaItemRequest> items) {
        Product product = findProduct(productId);
        List<String> images = storedUrls(items, ProductMediaType.IMAGE);
        List<String> videos = storedUrls(items, ProductMediaType.VIDEO);
        if (images.size() > MAX_IMAGES || videos.size() > MAX_VIDEOS) {
            throw validation("media: Tối đa 8 ảnh và 2 video");
        }
        if (Stream.concat(images.stream(), videos.stream()).distinct().count() < items.size()) {
            throw validation("media: Link ảnh/video bị trùng");
        }

        String changes = AuditChanges.between(
                describe(currentUrls(productId, ProductMediaType.IMAGE), currentUrls(productId, ProductMediaType.VIDEO)),
                describe(images, videos));
        if (!changes.isEmpty()) {
            audit.log(AuditAction.PRODUCT_MEDIA_CHANGED, AuditTarget.PRODUCT, productId, product.getName(), changes);
        }

        // Xóa → flush → thêm mới, để không vướng uq_product_media_primary (như StaffProductService.update)
        productMediaRepository.deleteByProductIdAndType(productId, ProductMediaType.IMAGE);
        productMediaRepository.deleteByProductIdAndType(productId, ProductMediaType.VIDEO);
        productMediaRepository.flush();

        List<ProductMedia> media = new ArrayList<>();
        addAll(media, product, ProductMediaType.IMAGE, images);
        addAll(media, product, ProductMediaType.VIDEO, videos);
        product.setUpdatedAt(Instant.now(clock));
        return productMediaRepository.saveAll(media).stream().map(this::toDto).toList();
    }

    private List<String> storedUrls(List<MediaItemRequest> items, ProductMediaType type) {
        return items.stream().filter(i -> i.type().equals(type.name())).map(i -> mediaUrls.toStored(i.url())).toList();
    }

    private static Map<String, List<String>> describe(List<String> images, List<String> videos) {
        Map<String, List<String>> m = new LinkedHashMap<>();
        m.put("Ảnh", images);
        m.put("Video", videos);
        return m;
    }

    private List<String> currentUrls(Long productId, ProductMediaType type) {
        return productMediaRepository.findByProductIdAndTypeOrderBySortOrderAscIdAsc(productId, type).stream()
                .map(ProductMedia::getUrl).toList();
    }

    private static void addAll(List<ProductMedia> media, Product product, ProductMediaType type, List<String> urls) {
        for (int i = 0; i < urls.size(); i++) {
            ProductMedia m = new ProductMedia();
            m.setProduct(product);
            m.setType(type);
            m.setUrl(urls.get(i));
            m.setPrimary(type == ProductMediaType.IMAGE && i == 0);
            m.setSortOrder(i);
            media.add(m);
        }
    }

    private MediaDto toDto(ProductMedia m) {
        return new MediaDto(m.getId(), m.getType(), mediaUrls.toPublic(m.getUrl()), m.getPrimary(), m.getSortOrder());
    }

    private Product findProduct(Long id) {
        return productRepository.findById(id).orElseThrow(() -> ApiException.notFound("Không tìm thấy sản phẩm"));
    }

    private static ApiException validation(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", message);
    }
}
