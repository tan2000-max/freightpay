import { ApolloClient, ApolloLink, HttpLink, InMemoryCache } from "@apollo/client";
import { demoLink } from "./demoLink";

const apiUrl = import.meta.env.VITE_API_URL ?? "http://localhost:8080";

export function createGraphqlClient(
  mode: "demo" | "live",
  accessToken: () => string | null,
) {
  const transport =
    mode === "demo"
      ? demoLink
      : new HttpLink({ uri: `${apiUrl}/graphql`, credentials: "include" });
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
