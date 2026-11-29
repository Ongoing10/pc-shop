package com.pcshop.catalog.adapter.in.web;

import com.pcshop.catalog.application.CompatibilityService;
import com.pcshop.catalog.application.view.CatalogViews.RuleView;
import com.pcshop.catalog.domain.compatibility.RuleDefinition;
import com.pcshop.catalog.domain.compatibility.RuleType;
import com.pcshop.common.quarkus.CurrentUser;
import com.pcshop.contracts.ResponseData;
import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PATCH;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;

import java.util.List;

/**
 * Quản trị luật tương thích (permission product:write). Quy tắc hợp lệ của một luật: {@link RuleDefinition}.
 * Không có DELETE: collection dùng is_active, "xóa" = PATCH .../active.
 */
@Path("/api/v1/admin/compatibility-rules")
@Authenticated
public class AdminCompatibilityRuleResource {

    public record RuleRequest(@NotBlank @Pattern(regexp = "^[A-Z0-9_]+$", message = "Mã chỉ gồm A-Z, 0-9, _") String code,
                              @NotBlank String name, @NotBlank String sourceCategory, String targetCategory,
                              @NotBlank String ruleType, String sourceField, String targetField,
                              @Positive Double margin, @Positive Integer maxCount,
                              @NotNull @Min(1) @Max(2) Integer severity, @NotBlank String messageTemplate) {

        RuleDefinition definition() {
            return new RuleDefinition(name, sourceCategory, targetCategory, RuleType.parse(ruleType), sourceField,
                    targetField, margin, maxCount, severity, messageTemplate);
        }
    }

    public record UpdateRuleRequest(@NotBlank String name, @NotBlank String sourceCategory,
                                    String targetCategory, @NotBlank String ruleType,
                                    String sourceField, String targetField,
                                    @Positive Double margin, @Positive Integer maxCount,
                                    @NotNull @Min(1) @Max(2) Integer severity, @NotBlank String messageTemplate) {

        RuleDefinition definition() {
            return new RuleDefinition(name, sourceCategory, targetCategory, RuleType.parse(ruleType), sourceField,
                    targetField, margin, maxCount, severity, messageTemplate);
        }
    }

    public record ActiveRequest(@NotNull Boolean active) {
    }

    public record BulkActiveRequest(@NotEmpty List<String> codes, @NotNull Boolean active) {
    }

    @Inject
    CompatibilityService rules;

    @Inject
    CurrentUser currentUser;

    @GET
    public ResponseData<List<RuleView>> list() {
        requireWrite();
        return ResponseData.success(rules.listRules());
    }

    @GET
    @Path("/{code}")
    public ResponseData<RuleView> detail(@PathParam("code") String code) {
        requireWrite();
        return ResponseData.success(rules.rule(code));
    }

    @POST
    public ResponseData<RuleView> create(@Valid RuleRequest r) {
        requireWrite();
        return ResponseData.success(rules.createRule(r.code(), r.definition()));
    }

    @PUT
    @Path("/{code}")
    public ResponseData<RuleView> update(@PathParam("code") String code, @Valid UpdateRuleRequest r) {
        requireWrite();
        return ResponseData.success(rules.updateRule(code, r.definition()));
    }

    @PATCH
    @Path("/{code}/active")
    public ResponseData<RuleView> setActive(@PathParam("code") String code, @Valid ActiveRequest request) {
        requireWrite();
        return ResponseData.success(rules.setRuleActive(code, request.active()));
    }

    @PATCH
    @Path("/bulk/active")
    public ResponseData<List<RuleView>> setActiveBulk(@Valid BulkActiveRequest request) {
        requireWrite();
        return ResponseData.success(rules.setRulesActive(request.codes(), request.active()));
    }

    private void requireWrite() {
        currentUser.requirePermission("product:write");
    }
}
