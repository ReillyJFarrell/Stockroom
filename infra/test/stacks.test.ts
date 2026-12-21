import { App } from "aws-cdk-lib";
import { Match, Template } from "aws-cdk-lib/assertions";
import { expect, test } from "vitest";
import { GitHubDeployStack } from "../lib/github-deploy-stack";
import { StockroomStack } from "../lib/stockroom-stack";

// Skips bundling the Lambda code, which these tests don't look at.
const createApp = () => new App({ context: { "aws:cdk:bundling-stacks": [] } });

const createStockroom = (alarmEmail?: string) =>
  Template.fromStack(
    new StockroomStack(createApp(), "Test", {
      authIssuer: "https://test.us.auth0.com/",
      authAudience: "stockroom-api",
      alarmEmail,
    }),
  );

test("the API can read the database secret but doesn't hold it", () => {
  const template = createStockroom();
  template.hasResourceProperties("AWS::Lambda::Function", {
    Environment: {
      Variables: Match.objectLike({ DATABASE_URL_PARAMETER: "/stockroom/database-url" }),
    },
  });
  template.hasResourceProperties("AWS::IAM::Policy", {
    PolicyDocument: {
      Statement: Match.arrayWith([
        Match.objectLike({ Action: Match.arrayWith(["ssm:GetParameter"]) }),
      ]),
    },
  });
});

test("the public URL is rate limited", () => {
  createStockroom().hasResourceProperties("AWS::ApiGatewayV2::Stage", {
    DefaultRouteSettings: { ThrottlingRateLimit: 20, ThrottlingBurstLimit: 40 },
  });
});

test("alarms send email only when an address is set", () => {
  createStockroom().resourceCountIs("AWS::SNS::Subscription", 0);

  const template = createStockroom("me@example.com");
  template.hasResourceProperties("AWS::SNS::Subscription", {
    Endpoint: "me@example.com",
  });
  const alarms = Object.values(template.findResources("AWS::CloudWatch::Alarm"));
  expect(alarms).toHaveLength(2);
  for (const alarm of alarms) expect(alarm.Properties.AlarmActions).toHaveLength(1);
});

test("only the main branch can deploy", () => {
  const stack = new GitHubDeployStack(createApp(), "Test", { repository: "me@1/repo@2" });
  Template.fromStack(stack).hasResourceProperties("AWS::IAM::Role", {
    AssumeRolePolicyDocument: {
      Statement: [
        Match.objectLike({
          Action: "sts:AssumeRoleWithWebIdentity",
          Condition: {
            StringEquals: {
              "token.actions.githubusercontent.com:aud": "sts.amazonaws.com",
              "token.actions.githubusercontent.com:sub":
                "repo:me@1/repo@2:ref:refs/heads/main",
            },
          },
        }),
      ],
    },
  });
});
