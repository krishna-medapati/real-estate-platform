#!/usr/bin/env python3
"""PrimeHaven fixes. Usage: python3 apply_fixes.py /path/to/real-estate-platform
Applies: 1) property ownership check  2) visit cancel ownership  3) inquiry relatedVisits only for the caller
         4) 400/404 from property-service -> clean 404 (not 500)  5) 401 instead of 403 when no/invalid token."""
import sys, pathlib

root = pathlib.Path(sys.argv[1] if len(sys.argv) > 1 else ".").expanduser()
J = "src/main/java/com/primehaven"

def patch(rel, pairs):
    p = root / rel
    s = p.read_text()
    for old, new in pairs:
        if new in s:
            continue  # already applied
        if old not in s:
            sys.exit(f"ERROR: expected text not found in {rel}:\n{old[:80]}")
        s = s.replace(old, new, 1)
    p.write_text(s)
    print("patched", rel)

# ---------- 1. property ownership ----------
patch(f"property-service/{J}/property/service/PropertyService.java", [
 ("import org.springframework.stereotype.Service;",
  "import org.springframework.security.access.AccessDeniedException;\nimport org.springframework.stereotype.Service;"),
 ("    public Property update(Long id, PropertyRequest request) {\n        Property property = findById(id);\n",
  "    private Property findOwned(Long id, String username) {\n        Property property = findById(id);\n"
  "        if (!username.equals(property.getAgentUsername())) {\n"
  "            throw new AccessDeniedException(\"You can only modify your own properties\");\n        }\n        return property;\n    }\n\n"
  "    public Property update(Long id, PropertyRequest request, String username) {\n        Property property = findOwned(id, username);\n"),
 ("    public Property updateStatus(Long id, StatusUpdateRequest request) {\n        Property property = findById(id);\n",
  "    public Property updateStatus(Long id, StatusUpdateRequest request, String username) {\n        Property property = findOwned(id, username);\n"),
 ("    public void delete(Long id) {\n        propertyRepository.deleteById(id);\n    }",
  "    public void delete(Long id, String username) {\n        Property property = findOwned(id, username);\n        propertyRepository.delete(property);\n    }"),
])
patch(f"property-service/{J}/property/controller/PropertyController.java", [
 ("update(@PathVariable Long id, @Valid @RequestBody PropertyRequest request) {\n        return ResponseEntity.ok(propertyService.update(id, request));",
  "update(@PathVariable Long id, @Valid @RequestBody PropertyRequest request, Authentication auth) {\n        return ResponseEntity.ok(propertyService.update(id, request, auth.getName()));"),
 ("updateStatus(@PathVariable Long id, @Valid @RequestBody StatusUpdateRequest request) {\n        return ResponseEntity.ok(propertyService.updateStatus(id, request));",
  "updateStatus(@PathVariable Long id, @Valid @RequestBody StatusUpdateRequest request, Authentication auth) {\n        return ResponseEntity.ok(propertyService.updateStatus(id, request, auth.getName()));"),
 ("delete(@PathVariable Long id) {\n        propertyService.delete(id);",
  "delete(@PathVariable Long id, Authentication auth) {\n        propertyService.delete(id, auth.getName());"),
])
patch(f"property-service/{J}/property/config/GlobalExceptionHandler.java", [
 ("import org.springframework.web.bind.annotation.ExceptionHandler;",
  "import org.springframework.security.access.AccessDeniedException;\nimport org.springframework.web.bind.annotation.ExceptionHandler;"),
 ("    @ExceptionHandler(IllegalArgumentException.class)",
  "    @ExceptionHandler(AccessDeniedException.class)\n    public ResponseEntity<Map<String, String>> handleForbidden(AccessDeniedException ex) {\n"
  "        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of(\"error\", ex.getMessage()));\n    }\n\n"
  "    @ExceptionHandler(IllegalArgumentException.class)"),
])

# ---------- 2. visit cancel ownership ----------
patch(f"visit-service/{J}/visit/service/VisitService.java", [
 ("import org.springframework.stereotype.Service;",
  "import org.springframework.security.access.AccessDeniedException;\nimport org.springframework.stereotype.Service;"),
 ("    public void cancel(Long id) {\n        Visit visit = findById(id);\n",
  "    public void cancel(Long id, String username, boolean isAgent) {\n        Visit visit = findById(id);\n"
  "        if (!isAgent && !username.equals(visit.getUserId())) {\n"
  "            throw new AccessDeniedException(\"You can only cancel your own visits\");\n        }\n"),
])
patch(f"visit-service/{J}/visit/controller/VisitController.java", [
 ("cancel(@PathVariable Long id) {\n        visitService.cancel(id);",
  "cancel(@PathVariable Long id, Authentication auth) {\n"
  "        boolean isAgent = auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals(\"ROLE_AGENT\"));\n"
  "        visitService.cancel(id, auth.getName(), isAgent);"),
])

# ---------- 3. inquiry: only the caller's own visits ----------
patch(f"inquiry-service/{J}/inquiry/service/InquiryService.java", [
 ("        var relatedVisits = visitClient.getVisitsForProperty(request.getPropertyId(), bearerToken);",
  "        var relatedVisits = visitClient.getVisitsForProperty(request.getPropertyId(), bearerToken).stream()\n"
  "                .filter(v -> username.equals(v.getUserId()))\n                .toList();"),
])

# ---------- 4. property-service 400/404 -> clean 404; service down -> 503 ----------
for svc, pkg in (("visit-service", "visit"), ("inquiry-service", "inquiry")):
    rel = f"{svc}/{J}/{pkg}/config/GlobalExceptionHandler.java"
    p = root / rel
    s = p.read_text()
    if "handleDownstream" in s:
        print("already patched", rel); continue
    if svc == "visit-service":  # replace the old NotFound-only handler
        start = s.index("    @ExceptionHandler(HttpClientErrorException.NotFound.class)")
        s = s[:start].rstrip() + "\n}\n"
    s = s.replace("import java.util.Map;",
        "import org.springframework.web.client.HttpClientErrorException;\nimport org.springframework.web.client.ResourceAccessException;\n\nimport java.util.Map;", 1) \
        if "HttpClientErrorException;" not in s else s.replace("import java.util.Map;",
        "import org.springframework.web.client.ResourceAccessException;\n\nimport java.util.Map;", 1)
    extra = (
        "\n    @ExceptionHandler(HttpClientErrorException.class)\n"
        "    public ResponseEntity<Map<String, String>> handleDownstream(HttpClientErrorException ex) {\n"
        "        HttpStatus s = (ex.getStatusCode().value() == 400 || ex.getStatusCode().value() == 404)\n"
        "                ? HttpStatus.NOT_FOUND : HttpStatus.valueOf(ex.getStatusCode().value());\n"
        "        String msg = s == HttpStatus.NOT_FOUND ? \"Referenced property does not exist\" : \"Downstream service rejected the request\";\n"
        "        return ResponseEntity.status(s).body(Map.of(\"error\", msg));\n    }\n\n"
        "    @ExceptionHandler(ResourceAccessException.class)\n"
        "    public ResponseEntity<Map<String, String>> handleUnavailable(ResourceAccessException ex) {\n"
        "        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of(\"error\", \"A required service is temporarily unavailable\"));\n    }\n}\n")
    s = s.rstrip()
    assert s.endswith("}")
    s = s[:-1].rstrip() + "\n" + extra
    p.write_text(s)
    print("patched", rel)

# ---------- 5. 401 (not 403) when the token is missing/invalid ----------
for svc, pkg in (("property-service", "property"), ("visit-service", "visit"), ("inquiry-service", "inquiry")):
    patch(f"{svc}/{J}/{pkg}/config/SecurityConfig.java", [
     ("import org.springframework.http.HttpMethod;",
      "import org.springframework.http.HttpMethod;\nimport org.springframework.http.HttpStatus;\nimport org.springframework.security.web.authentication.HttpStatusEntryPoint;"),
     (".csrf(csrf -> csrf.disable())",
      ".csrf(csrf -> csrf.disable())\n            .exceptionHandling(e -> e.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))"),
    ])


# ---------- unit tests (only if you copied them into the services) ----------
def patch_opt(rel, pairs):
    if (root / rel).exists():
        patch(rel, pairs)

T = "src/test/java/com/primehaven"
patch_opt(f"property-service/{T}/property/service/PropertyServiceTest.java", [
 ('service.update(1L, req("New", 200, "Commercial"))', 'service.update(1L, req("New", 200, "Commercial"), "agent1")'),
 ('service.update(5L, req("x", 1, "x"))', 'service.update(5L, req("x", 1, "x"), "agent1")'),
 ('service.updateStatus(1L, r)', 'service.updateStatus(1L, r, "agent1")'),
 ('        service.delete(1L);\n        verify(repo).deleteById(1L);',
  '        when(repo.findById(1L)).thenReturn(Optional.of(existing()));\n        service.delete(1L, "agent1");\n        verify(repo).delete(any(Property.class));'),
 ('    void delete_delegatesToRepository() {',
  '    void update_byDifferentAgent_isForbidden() {\n        when(repo.findById(1L)).thenReturn(Optional.of(existing()));\n'
  '        assertThatThrownBy(() -> service.update(1L, req("x", 1, "x"), "agent2"))\n'
  '                .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);\n        verify(repo, never()).save(any());\n    }\n\n    @Test\n    void delete_delegatesToRepository() {'),
])
patch_opt(f"visit-service/{T}/visit/service/VisitServiceTest.java", [
 ('Visit v = new Visit(); v.setVisitId(1L); v.setStatus(VisitStatus.SCHEDULED);',
  'Visit v = new Visit(); v.setVisitId(1L); v.setUserId("client1"); v.setStatus(VisitStatus.SCHEDULED);'),
 ('service.cancel(1L);', 'service.cancel(1L, "client1", false);'),
 ('service.cancel(9L)', 'service.cancel(9L, "client1", false)'),
 ('    void cancel_missingVisit_throws() {',
  '    void cancel_anotherClientsVisit_isForbidden() {\n        Visit v = new Visit(); v.setVisitId(1L); v.setUserId("client1"); v.setStatus(VisitStatus.SCHEDULED);\n'
  '        when(repo.findById(1L)).thenReturn(Optional.of(v));\n'
  '        assertThatThrownBy(() -> service.cancel(1L, "client2", false))\n'
  '                .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);\n'
  '        assertThat(v.getStatus()).isEqualTo(VisitStatus.SCHEDULED);\n    }\n\n    @Test\n    void cancel_agentCanCancelAnyVisit() {\n'
  '        Visit v = new Visit(); v.setVisitId(1L); v.setUserId("client1"); v.setStatus(VisitStatus.SCHEDULED);\n'
  '        when(repo.findById(1L)).thenReturn(Optional.of(v));\n        service.cancel(1L, "agent1", true);\n'
  '        assertThat(v.getStatus()).isEqualTo(VisitStatus.CANCELLED);\n    }\n\n    @Test\n    void cancel_missingVisit_throws() {'),
])
patch_opt(f"inquiry-service/{T}/inquiry/service/InquiryServiceTest.java", [
 ('        visit.setVisitId(7L);', '        visit.setVisitId(7L);\n        visit.setUserId("client1");'),
 ('    void create_noVisits_returnsEmptyListNotNull() {',
  'void create_otherClientsVisits_areNotExposed() {\n        VisitDto mine = new VisitDto(); mine.setVisitId(1L); mine.setUserId("client1");\n'
  '        VisitDto theirs = new VisitDto(); theirs.setVisitId(2L); theirs.setUserId("client2");\n'
  '        when(propertyClient.getProperty(10L, "Bearer t")).thenReturn(new PropertyDto());\n'
  '        when(visitClient.getVisitsForProperty(10L, "Bearer t")).thenReturn(List.of(mine, theirs));\n'
  '        InquiryResponse res = service.createInquiry(req(10L, "hi"), "client1", "Bearer t");\n'
  '        assertThat(res.getRelatedVisits()).extracting(VisitDto::getVisitId).containsExactly(1L);\n    }\n\n    @Test\n    void create_noVisits_returnsEmptyListNotNull() {'),
])

print("\nDone. Restart property-service, visit-service and inquiry-service.")
