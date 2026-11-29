package com.pcshop.common.quarkus;

import com.pcshop.contracts.BusinessException;
import com.pcshop.kernel.DomainException;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;

/** DomainException (vi phạm quy tắc nghiệp vụ từ domain) → cùng envelope với BusinessException. */
@Provider
public class DomainExceptionMapper implements ExceptionMapper<DomainException> {

    private final BusinessExceptionMapper business = new BusinessExceptionMapper();

    @Override
    public Response toResponse(DomainException ex) {
        return business.toResponse(BusinessException.from(ex));
    }
}
