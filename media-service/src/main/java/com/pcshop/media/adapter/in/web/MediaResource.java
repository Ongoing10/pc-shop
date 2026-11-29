package com.pcshop.media.adapter.in.web;

import com.pcshop.common.quarkus.CurrentUser;
import com.pcshop.contracts.BulkErrors;
import com.pcshop.contracts.BusinessException;
import com.pcshop.contracts.ErrorCode;
import com.pcshop.contracts.ResponseData;
import com.pcshop.media.application.MediaFileView;
import com.pcshop.media.application.MediaService;
import com.pcshop.media.domain.BucketPolicy;
import com.pcshop.media.domain.MediaFile;
import io.quarkus.security.Authenticated;
import jakarta.annotation.security.PermitAll;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.jboss.resteasy.reactive.RestForm;
import org.jboss.resteasy.reactive.multipart.FileUpload;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/**
 * Upload / tải file. Quyền upload, loại file và dung lượng theo từng bucket: {@link BucketPolicy} (domain).
 * Ở đây chỉ lo phần HTTP: multipart, header Content-Disposition / cache.
 */
@Path("/api/v1/media")
public class MediaResource {

    public record BulkDeleteRequest(@NotEmpty @Size(max = BulkErrors.MAX_ITEMS) List<Long> ids) {
    }

    @Inject
    MediaService media;

    @Inject
    CurrentUser currentUser;

    @POST
    @Path("/upload")
    @Authenticated
    @Consumes(MediaType.MULTIPART_FORM_DATA)
    public ResponseData<MediaFileView> upload(@RestForm("file") FileUpload file, @RestForm("bucket") String bucket)
            throws Exception {
        if (file == null || file.uploadedFile() == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST,
                    "Thiếu file hoặc bucket không hợp lệ " + BucketPolicy.ALL.keySet());
        }
        return ResponseData.success(media.upload(currentUser.require(), bucket, file.fileName(), file.size(),
                file.uploadedFile()));
    }

    /** Phục vụ file lưu trên ổ đĩa (profile local); đây là URL lưu trong cột url (dùng cho thẻ img). */
    @GET
    @Path("/files/{id}")
    @PermitAll
    public Response download(@PathParam("id") long id) throws Exception {
        return fileResponse(media.readable(id, currentUser.get().orElse(null))).build();
    }

    /**
     * Nội dung file dạng blob cho frontend: {@code fetch(url, {headers: {Authorization}})} → {@code .blob()}
     * → {@code URL.createObjectURL}. Bucket công khai không cần token; bucket nội bộ cần ADMIN hoặc knowledge:write.
     */
    @GET
    @Path("/files/{id}/view")
    @PermitAll
    public Response view(@PathParam("id") long id) throws Exception {
        MediaFile file = media.readable(id, currentUser.get().orElse(null));
        return fileResponse(file).header("Content-Length", file.fileSize()).build();
    }

    /** Metadata của file (tên, loại, dung lượng, bucket, url). */
    @GET
    @Path("/files/{id}/info")
    @PermitAll
    public ResponseData<MediaFileView> info(@PathParam("id") long id) {
        return ResponseData.success(media.info(id, currentUser.get().orElse(null)));
    }

    /** Xóa thật bản ghi + file trong storage (người upload hoặc ADMIN). */
    @DELETE
    @Path("/files/{id}")
    @Authenticated
    public ResponseData<Void> delete(@PathParam("id") long id) throws Exception {
        media.delete(currentUser.require(), id);
        return ResponseData.success(null);
    }

    /** Xóa thật nhiều file (người upload hoặc ADMIN), "tất cả hoặc không" với bản ghi. */
    @POST
    @Path("/files/bulk-delete")
    @Authenticated
    public ResponseData<Map<String, Integer>> deleteAll(@Valid BulkDeleteRequest request) {
        return ResponseData.success(Map.of("deleted", media.deleteAll(currentUser.require(), request.ids())));
    }

    /** Header chung khi trả nội dung file: đuôi không được phép thì trả dạng tải về, không hiển thị inline. */
    private Response.ResponseBuilder fileResponse(MediaFile file) throws Exception {
        String mime = file.servedMimeType();
        return Response.ok(media.open(file), mime == null ? MediaType.APPLICATION_OCTET_STREAM : mime)
                .header("Content-Disposition", contentDisposition(mime == null ? "attachment" : "inline", file.fileName()))
                .header("X-Content-Type-Options", "nosniff")
                .header("Cache-Control", file.isInternal() ? "private, max-age=300" : "public, max-age=86400");
    }

    /** Tên file người dùng đặt: bỏ ký tự phá header (", \, xuống dòng), kèm filename* UTF-8 cho tên tiếng Việt. */
    static String contentDisposition(String type, String fileName) {
        String name = fileName == null || fileName.isBlank() ? "file" : fileName;
        String ascii = name.replaceAll("[^\\x20-\\x7E]", "_").replaceAll("[\"\\\\]", "_");
        String encoded = URLEncoder.encode(name, StandardCharsets.UTF_8).replace("+", "%20");
        return type + "; filename=\"" + ascii + "\"; filename*=UTF-8''" + encoded;
    }
}
