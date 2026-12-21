import { CfnOutput, Duration, Stack, type StackProps } from "aws-cdk-lib";
import {
  OpenIdConnectProvider,
  PolicyStatement,
  Role,
  WebIdentityPrincipal,
} from "aws-cdk-lib/aws-iam";
import type { Construct } from "constructs";
import { DATABASE_URL_PARAMETER } from "./stockroom-stack";

export interface GitHubDeployStackProps extends StackProps {
  /**
   * owner@ownerId/name@repositoryId. GitHub puts the ids in the tokens of
   * repositories created since July 2026, so a reused name can't get in.
   */
  repository: string;
}

/**
 * Lets the deploy workflow sign in to AWS with a short-lived GitHub token, so no
 * AWS keys are stored in GitHub. Deployed once by hand.
 */
export class GitHubDeployStack extends Stack {
  constructor(scope: Construct, id: string, props: GitHubDeployStackProps) {
    super(scope, id, props);

    const issuer = "token.actions.githubusercontent.com";
    const provider = new OpenIdConnectProvider(this, "GitHub", {
      url: `https://${issuer}`,
      clientIds: ["sts.amazonaws.com"],
    });
    const role = new Role(this, "DeployRole", {
      description: `Deploys Stockroom from the main branch of ${props.repository}`,
      maxSessionDuration: Duration.hours(1),
      assumedBy: new WebIdentityPrincipal(provider.openIdConnectProviderArn, {
        StringEquals: {
          [`${issuer}:aud`]: "sts.amazonaws.com",
          // Pull requests and other branches can't use this role.
          [`${issuer}:sub`]: `repo:${props.repository}:ref:refs/heads/main`,
        },
      }),
    });
    // CDK's own roles do the deploying. This role may only switch to them.
    role.addToPolicy(
      new PolicyStatement({
        actions: ["sts:AssumeRole"],
        resources: [`arn:aws:iam::${this.account}:role/cdk-*-${this.account}-*`],
      }),
    );
    // Migrations run from the workflow, so it needs the connection string.
    role.addToPolicy(
      new PolicyStatement({
        actions: ["ssm:GetParameter"],
        resources: [
          `arn:aws:ssm:${this.region}:${this.account}:parameter${DATABASE_URL_PARAMETER}`,
        ],
      }),
    );

    new CfnOutput(this, "DeployRoleArn", { value: role.roleArn });
  }
}
