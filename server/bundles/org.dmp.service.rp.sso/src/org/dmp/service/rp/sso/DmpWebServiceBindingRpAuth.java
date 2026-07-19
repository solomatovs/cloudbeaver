/*
 * DBeaver - Universal Database Manager
 * Copyright (C) 2010-2026 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.dmp.service.rp.sso;

import io.cloudbeaver.server.graphql.GraphQLEndpoint;
import io.cloudbeaver.service.DBWBindingContext;
import io.cloudbeaver.service.WebServiceBindingBase;
import org.jkiss.utils.CommonUtils;

/**
 * Re-binds the single GraphQL field {@code mutation.federatedLogin} to
 * {@link DmpRpAuthServiceImpl} (which allows trusted+federated providers — the fork's
 * reverseProxy). Contributes NO schema (null): the type definitions stay the upstream
 * ones from WebServiceBindingAuth; a later dataFetcher registration for the same field
 * simply replaces the earlier one in graphql-java's runtime wiring.
 *
 * Ordering: service bindings run in bundle resolution order, which is alphabetical by
 * bundle symbolic name in the Tycho-materialized product (bundles.info) — org.dmp.* comes
 * after io.cloudbeaver.*, so this registration wins. If that ever changes, the failure is
 * loud (RP login button returns the upstream "not allowed via GQL API" error), not silent.
 */
public class DmpWebServiceBindingRpAuth extends WebServiceBindingBase<DmpRpAuthService> {

    public DmpWebServiceBindingRpAuth() {
        super(DmpRpAuthService.class, new DmpRpAuthServiceImpl(), null);
    }

    @Override
    public void bindWiring(DBWBindingContext model) {
        model.getMutationType()
            .dataFetcher("federatedLogin", env -> getService(env).federatedLogin(
                GraphQLEndpoint.getServletRequestOrThrow(env),
                getWebSession(env, false),
                getArgumentVal(env, "provider"),
                getArgument(env, "configuration"),
                CommonUtils.toBoolean(getArgument(env, "linkUser")),
                CommonUtils.toBoolean(getArgument(env, "forceSessionsLogout"))
            ));
    }
}
