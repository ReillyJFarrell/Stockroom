import { App } from "aws-cdk-lib";
import { GitHubDeployStack } from "../lib/github-deploy-stack";
import { StockroomStack } from "../lib/stockroom-stack";

function requireEnv(name: string): string {
  const value = process.env[name];
  if (!value) throw new Error(`Set the ${name} environment variable`);
  return value;
}

const app = new App();

new StockroomStack(app, "Stockroom", {
  authIssuer: requireEnv("AUTH_ISSUER"),
  authAudience: requireEnv("AUTH_AUDIENCE"),
  alarmEmail: process.env.ALARM_EMAIL,
});

new GitHubDeployStack(app, "StockroomGitHubDeploy", {
  repository: "ReillyJFarrell@66333267/Stockroom@1506142463",
});
