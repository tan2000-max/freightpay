import { ApolloClient, ApolloLink, HttpLink, InMemoryCache } from "@apollo/client";
import { demoLink } from "./demoLink";

export function resolveApiUrl(configuredApiUrl: string | undefined) {
  return configuredApiUrl ?? "http://localhost:8080";
}

export function graphqlUri(configuredApiUrl: string) {
  return `${configuredApiUrl}/graphql`;
}

const apiUrl = resolveApiUrl(import.meta.env.VITE_API_URL);

export function createGraphqlClient(
  mode: "demo" | "live",
  accessToken: () => string | null,
) {
  const transport =
    mode === "demo"
      ? demoLink
      : new HttpLink({ uri: graphqlUri(apiUrl), credentials: "include" });
  const authorization = new ApolloLink((operation, forward) => {
    const token = accessToken();
    operation.setContext(({ headers = {} }: { headers?: Record<string, string> }) => ({
      headers: token ? { ...headers, authorization: `Bearer ${token}` } : headers,
    }));
    return forward(operation);
  });

  return new ApolloClient({
    cache: new InMemoryCache(),
    link: authorization.concat(transport),
    defaultOptions: {
      watchQuery: { fetchPolicy: mode === "demo" ? "cache-first" : "cache-and-network" },
    },
  });
}

export { apiUrl };
