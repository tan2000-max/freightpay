import { describe, expect, it } from "vitest";
import { graphqlUri, resolveApiUrl } from "./apollo";

describe("API URL selection", () => {
  it("uses same-origin GraphQL when the build-time API URL is empty", () => {
    expect(resolveApiUrl("")).toBe("");
    expect(graphqlUri("")).toBe("/graphql");
  });

  it("keeps the direct-development backend when the variable is absent", () => {
    expect(resolveApiUrl(undefined)).toBe("http://localhost:8080");
    expect(graphqlUri(resolveApiUrl(undefined))).toBe("http://localhost:8080/graphql");
  });

  it("uses an explicitly configured API origin", () => {
    expect(graphqlUri("https://api.freightpay.test"))
      .toBe("https://api.freightpay.test/graphql");
  });
});
