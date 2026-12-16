/** 
 * HttpStatusException.java
 * 
 * Copyright 2026 President and Fellows of Harvard College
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
package org.filteredpush.qc.sciname.services;

import java.util.List;
import java.util.Map;

/**
 * A non-success HTTP response from a service, carrying the status code and headers (e.g. Retry-After) 
 * so that {@link ServiceRetrier} can apply the retry policy.  Deliberately not an IOException, which 
 * would be treated as a transport failure.
 */
public class HttpStatusException extends Exception {

	private static final long serialVersionUID = 1L;
	
	private final int code;
	private final transient Map<String,List<String>> headers;
	private final String body;

	public HttpStatusException(int code, String message, Map<String,List<String>> headers, String body) { 
		super(message);
		this.code = code;
		this.headers = headers;
		this.body = body;
	}

	public int getCode() { return code; }
	public Map<String,List<String>> getHeaders() { return headers; }
	public String getBody() { return body; }

}
