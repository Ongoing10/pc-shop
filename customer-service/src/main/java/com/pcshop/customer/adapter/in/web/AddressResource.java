package com.pcshop.customer.adapter.in.web;

import com.pcshop.common.quarkus.CurrentUser;
import com.pcshop.contracts.ResponseData;
import com.pcshop.customer.application.AddressBookService;
import com.pcshop.customer.application.view.AddressView;
import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PATCH;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;

import java.util.List;
import java.util.UUID;

/**
 * Sổ địa chỉ của chính người đang đăng nhập (không có API xem địa chỉ của người khác).
 * Địa chỉ đầu tiên tự thành mặc định; mỗi user tối đa 1 địa chỉ mặc định (có thêm unique index một phần trong DB).
 */
@Path("/api/v1/addresses")
@Authenticated
public class AddressResource {

    public record AddressRequest(
            @NotBlank @Size(max = 255) String receiverName,
            @NotBlank @Pattern(regexp = "^0\\d{9}$", message = "Số điện thoại không hợp lệ") String receiverPhone,
            @NotBlank String provinceCode,
            @NotBlank String wardCode,
            @NotBlank @Size(max = 255) String addressDetail,
            Boolean isDefault) {

        AddressBookService.AddressInput input() {
            return new AddressBookService.AddressInput(receiverName, receiverPhone, provinceCode, wardCode,
                    addressDetail, isDefault);
        }
    }

    @Inject
    AddressBookService addresses;

    @Inject
    CurrentUser currentUser;

    @GET
    public ResponseData<List<AddressView>> list() {
        return ResponseData.success(addresses.list(userId()));
    }

    @GET
    @Path("/{id}")
    public ResponseData<AddressView> detail(@PathParam("id") long id) {
        return ResponseData.success(addresses.detail(userId(), id));
    }

    @POST
    public ResponseData<AddressView> create(@Valid AddressRequest request) {
        return ResponseData.success(addresses.create(userId(), request.input()));
    }

    @PUT
    @Path("/{id}")
    public ResponseData<AddressView> update(@PathParam("id") long id, @Valid AddressRequest request) {
        return ResponseData.success(addresses.update(userId(), id, request.input()));
    }

    /** Xóa thật. Xóa địa chỉ mặc định thì địa chỉ mới nhất còn lại thành mặc định. */
    @DELETE
    @Path("/{id}")
    public ResponseData<Void> delete(@PathParam("id") long id) {
        addresses.delete(userId(), id);
        return ResponseData.success(null);
    }

    @PATCH
    @Path("/{id}/default")
    public ResponseData<AddressView> makeDefault(@PathParam("id") long id) {
        return ResponseData.success(addresses.makeDefault(userId(), id));
    }

    private UUID userId() {
        return currentUser.require().id();
    }
}
