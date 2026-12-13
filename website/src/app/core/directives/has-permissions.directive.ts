import {
    Directive,
    effect,
    inject,
    input,
    TemplateRef,
    ViewContainerRef
} from '@angular/core';
import {PermissionService} from "../services/permission.service";
import {Permissions} from "../config/permissions";

@Directive({
  selector: '[hasPermissions]'
})
export class HasPermissionsDirective {
    private readonly permissionService = inject(PermissionService);
    private readonly templateRef = inject(TemplateRef<unknown>);
    private readonly viewContainer = inject(ViewContainerRef);
    private hasView = false;

    hasPermissions = input<Permissions[]>([]);

    constructor() {
        effect(() => {
            this.updateView(this.hasPermissions());
        });
    }

    private updateView(permissions: Permissions[]) {
        const allowed = permissions.length > 0 && this.permissionService.hasAnyOf(permissions);
        if (allowed && !this.hasView) {
            this.viewContainer.createEmbeddedView(this.templateRef);
            this.hasView = true;
        } else if (!allowed && this.hasView) {
            this.viewContainer.clear();
            this.hasView = false;
        }
    }

}
